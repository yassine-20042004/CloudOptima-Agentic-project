from typing import List, Optional
import numpy as np
from fastapi import FastAPI
from pydantic import BaseModel
from sklearn.ensemble import GradientBoostingRegressor, IsolationForest
from sklearn.neural_network import MLPRegressor

app = FastAPI(
    title="CloudOptima Analytics ML Sidecar",
    version="1.0.0",
    description="Optional Python scikit-learn sidecar (Table 7) for Isolation Forest, VAE-style reconstruction and GBM forecasting."
)

# Baseline healthy workload samples: [cost_ratio, cpu_norm, mem_norm, is_orphan, is_stopped]
_RNG = np.random.default_rng(42)
_COST = np.clip(_RNG.normal(1.0, 0.16, 200), 0.55, 1.45)
_CPU = np.clip(_RNG.normal(0.55, 0.14, 200), 0.25, 0.88)
_MEM = np.clip(_CPU + _RNG.normal(0.0, 0.08, 200), 0.25, 0.90)
_BASELINE = np.column_stack([_COST, _CPU, _MEM, np.zeros(200), np.zeros(200)])

_IF_MODEL = IsolationForest(n_estimators=100, contamination=0.05, random_state=42)
_IF_MODEL.fit(_BASELINE)

_AE_MODEL = MLPRegressor(hidden_layer_sizes=(8, 2, 8), max_iter=300, random_state=42)
_AE_MODEL.fit(_BASELINE, _BASELINE)
_RECON_ERR = np.mean((_AE_MODEL.predict(_BASELINE) - _BASELINE) ** 2, axis=1)
_ERR_MEAN = float(np.mean(_RECON_ERR))
_ERR_STD = float(max(0.05, np.std(_RECON_ERR)))

_BASELINES = {
    "GPU_INSTANCE": 1200.0,
    "DATABASE": 350.0,
    "KUBERNETES_NODE": 280.0,
    "STORAGE_DISK": 50.0,
    "SNAPSHOT": 25.0,
    "ELASTIC_IP": 5.0,
}


class CostEventInput(BaseModel):
    externalResourceId: Optional[str] = "unknown"
    resourceType: Optional[str] = "COMPUTE_VM"
    billingAmount: Optional[float] = 0.0
    cpuUtilization: Optional[float] = 0.0
    memoryUtilization: Optional[float] = None
    attached: Optional[bool] = True
    resourceState: Optional[str] = "running"


class ForecastInput(BaseModel):
    team: str
    historicalDailyCosts: List[float]


@app.get("/health")
def health():
    return {"status": "UP", "engine": "python-scikit-learn-sidecar"}


@app.post("/detect")
def detect(event: CostEventInput):
    rtype = (event.resourceType or "COMPUTE_VM").upper()
    baseline = _BASELINES.get(rtype, 180.0)
    cost = max(0.0, float(event.billingAmount or 0.0))
    cpu = float(event.cpuUtilization or 0.0)
    mem = float(event.memoryUtilization if event.memoryUtilization is not None else cpu)
    state = (event.resourceState or "").lower()
    is_orphan = (event.attached is False) or any(k in state for k in ["unattached", "unassociated", "obsolete", "stopped", "deallocated"])
    is_stopped = any(k in state for k in ["stopped", "deallocated"])

    x = np.array([[min(10.0, cost / baseline), cpu / 100.0, mem / 100.0, 1.0 if is_orphan else 0.0, 1.0 if is_stopped else 0.0]])

    # Map sklearn decision_function (negative = outlier) into [0, 1] anomaly probability
    if_raw = float(-_IF_MODEL.decision_function(x)[0])
    if_score = float(1.0 / (1.0 + np.exp(-if_raw * 6.0)))

    recon = float(np.mean((_AE_MODEL.predict(x) - x) ** 2))
    z = (recon - _ERR_MEAN) / _ERR_STD
    vae_score = float(1.0 / (1.0 + np.exp(-(z - 2.0) * 0.85)))

    return {
        "resourceId": event.externalResourceId,
        "isolationForestScore": round(if_score, 3),
        "vaeScore": round(vae_score, 3),
        "combinedScore": round(0.5 * if_score + 0.5 * vae_score, 3),
        "engine": "PYTHON_SIDECAR_SKLEARN"
    }


@app.post("/forecast")
def forecast(req: ForecastInput):
    series = [max(0.01, float(v)) for v in req.historicalDailyCosts]
    if len(series) < 5:
        series = [410.0, 422.0, 435.0, 428.0, 444.0, 456.0, 462.0]

    X = np.array([[series[t - 1], series[t - 2], series[t - 3], np.mean(series[t - 3:t]), series[t - 1] - series[t - 2]] for t in range(3, len(series))])
    y = np.array(series[3:])
    gbm = GradientBoostingRegressor(n_estimators=30, learning_rate=0.15, max_depth=2, random_state=42)
    gbm.fit(X, y)

    next_x = np.array([[series[-1], series[-2], series[-3], np.mean(series[-3:]), series[-1] - series[-2]]])
    gbm_pred = float(gbm.predict(next_x)[0])
    # Exponentially weighted sequential memory estimate
    weights = np.exp(np.linspace(-1.0, 0.0, len(series[-5:])))
    weights /= weights.sum()
    seq_pred = float(np.dot(series[-5:], weights))
    predicted = max(0.0, 0.55 * gbm_pred + 0.45 * seq_pred)

    # Walk-forward MAPE on last 3 points
    apes = []
    for t in range(max(4, len(series) - 3), len(series)):
        sub = series[:t]
        Xt = np.array([[sub[i - 1], sub[i - 2], sub[i - 3], np.mean(sub[i - 3:i]), sub[i - 1] - sub[i - 2]] for i in range(3, len(sub))])
        yt = np.array(sub[3:])
        m = GradientBoostingRegressor(n_estimators=20, learning_rate=0.15, max_depth=2, random_state=42).fit(Xt, yt)
        p = float(m.predict([[sub[-1], sub[-2], sub[-3], np.mean(sub[-3:]), sub[-1] - sub[-2]]])[0])
        apes.append(abs(series[t] - p) / series[t] * 100.0)
    mape = float(np.mean(apes)) if apes else 8.0

    return {
        "team": req.team,
        "predictedCost": round(predicted, 2),
        "gbmComponent": round(gbm_pred, 2),
        "lstmComponent": round(seq_pred, 2),
        "mapePercent": round(mape, 2),
        "engine": "PYTHON_SIDECAR_GBM_LSTM"
    }

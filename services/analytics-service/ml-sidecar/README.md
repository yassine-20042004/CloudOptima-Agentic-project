# CloudOptima Analytics Python ML Sidecar

Optional FastAPI + scikit-learn sidecar referenced in **Table 7 (p. 9)** and **Table 11 (p. 13)** of the Cahier des Charges.

`analytics-service` runs out of the box using its native Java 17 Isolation Forest, VAE, GBM, and LSTM implementations. When this sidecar is enabled, Java delegates scoring/forecasting over HTTP and automatically falls back to the native engine if the sidecar is unavailable.

## Run Locally
```bash
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8095
```

Then enable it on `analytics-service`:
```bash
ML_SIDECAR_ENABLED=true ML_SIDECAR_URL=http://localhost:8095
```

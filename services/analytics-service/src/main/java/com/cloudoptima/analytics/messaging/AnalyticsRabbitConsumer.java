package com.cloudoptima.analytics.messaging;

import com.cloudoptima.analytics.dto.ForecastBatchCommand;
import com.cloudoptima.analytics.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AnalyticsRabbitConsumer {

    private final AnalyticsService analyticsService;

    @RabbitListener(queues = "${cloudoptima.rabbitmq.queues.forecast}")
    public void handleForecastBatch(ForecastBatchCommand command) {
        log.info("RabbitMQ received forecast batch [{}] for team [{}]", command.getBatchId(), command.getTeam());
        analyticsService.generateForecast24h(command.getTeam(), command.getHistoricalDailyCosts());
    }
}

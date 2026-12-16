package com.cloudoptima.cost.messaging;

import com.cloudoptima.cost.dto.CostRecalculationCommand;
import com.cloudoptima.cost.service.CostAllocationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CostRabbitConsumer {

    private final CostAllocationService costAllocationService;

    @RabbitListener(queues = "${cloudoptima.rabbitmq.queues.recalculate}")
    public void handleRecalculationCommand(CostRecalculationCommand command) {
        log.info("RabbitMQ received recalculation command [{}] for team [{}]",
                command.getCommandId(), command.getTeam());
        costAllocationService.recalculateTeamAllocations(command.getTeam());
    }
}

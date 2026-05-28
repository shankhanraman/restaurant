package com.arogya.cafe.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderEventBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderStateChanged(OrderStateChangedEvent event) {
        messagingTemplate.convertAndSend("/topic/kitchen", event);
        messagingTemplate.convertAndSend("/topic/orders/" + event.customerId(), event);
        log.debug("Broadcast order {} {} -> {}", event.orderId(), event.previousStatus(), event.newStatus());
    }
}

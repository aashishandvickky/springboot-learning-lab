package com.learninglab.rewards.web;

import com.learninglab.rewards.events.RedemptionEventListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 📖 WHAT THIS IS — GET /api/stats: live numbers built by the KAFKA
 * CONSUMER (RedemptionEventListener). If they move after you redeem,
 * you've watched a message travel app → Kafka broker → back into the app.
 *
 * SPRING TRICK — ObjectProvider<T> = "inject T IF it exists". The listener
 * bean only exists when app.kafka.enabled=true, but this controller must
 * work in every profile. getIfAvailable() returns null instead of blowing
 * up the startup — compare with the hard dependencies in other classes.
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final ObjectProvider<RedemptionEventListener> listenerProvider;

    public StatsController(ObjectProvider<RedemptionEventListener> listenerProvider) {
        this.listenerProvider = listenerProvider;
    }

    @GetMapping
    public Map<String, Object> stats() {
        RedemptionEventListener listener = listenerProvider.getIfAvailable();
        if (listener == null) {
            return Map.of(
                    "kafka", "disabled",
                    "hint", "run with the mysql or docker profile to enable Kafka — see README Level 2");
        }
        return listener.snapshot();
    }
}

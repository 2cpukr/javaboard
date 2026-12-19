package com.javaboard.service.emergency;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/** Every {@link EmergencyAlertKind} bean, in screen order. */
@Component
public class EmergencyAlertKinds {

    private final List<EmergencyAlertKind> kinds;

    public EmergencyAlertKinds(List<EmergencyAlertKind> kinds) {
        this.kinds = kinds.stream().sorted(Comparator.comparingInt(EmergencyAlertKind::order)
                .thenComparing(EmergencyAlertKind::id)).toList();
    }

    public List<EmergencyAlertKind> all() {
        return kinds;
    }

    public boolean exists(String id) {
        return kinds.stream().anyMatch(kind -> kind.id().equals(id));
    }
}

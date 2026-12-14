package com.javaboard.service.system;

import java.util.List;

/**
 * A bean that shows how busy something on this server is right now (threads, connections, slots) on the system
 * status screen.
 */
public interface StatusGauge {

    List<Reading> readings();

    /**
     * @param label  what is measured
     * @param value  the reading (e.g. "3 / 10")
     * @param detail what the numbers mean, or when to worry
     * @param busy   everything in use or others waiting
     */
    record Reading(String label, String value, String detail, boolean busy) {
    }
}

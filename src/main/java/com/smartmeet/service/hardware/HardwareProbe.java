package com.smartmeet.service.hardware;

/**
 * Hardware discovery interface decoupling device detection from concrete FFmpeg invocation.
 */
public interface HardwareProbe {
    DeviceInventory probe();
}

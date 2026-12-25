package com.smartmeet.service.hardware;

import java.io.IOException;

/**
 * Abstraction for recording meeting screen, camera, and audio streams.
 */
public interface MediaCaptureService {

    CaptureRequest.CaptureSession startCapture(CaptureRequest request) throws IOException;

    CaptureRequest.CaptureResult stopCapture() throws IOException;

    boolean isRecording();
}

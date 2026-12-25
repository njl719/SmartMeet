package com.smartmeet.service.transcription;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Strategy interface for converting meeting audio/video files into meeting minutes text.
 */
public interface TranscriptionStrategy {

    String getEngineType();

    TranscriptionResult transcribe(Path mediaFile) throws IOException;
}

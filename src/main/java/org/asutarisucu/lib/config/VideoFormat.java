package org.asutarisucu.lib.config;

import java.util.Locale;

/**
 * Output container/codec for Clear Block Render. The ffmpeg arguments for each
 * entry live in {@link org.asutarisucu.core.FfmpegCommand#build}.
 */
public enum VideoFormat {
    /** VP9 in WebM (yuva420p). Plays in browsers, small files, keeps alpha. */
    WEBM_VP9("webm"),
    /** ProRes 4444 in MOV (yuva444p10le). Large files, for video editors, keeps alpha. */
    MOV_PRORES("mov"),
    /** H.264 in MP4 (yuv420p). Plays almost anywhere; transparent parts are filled with a background colour. */
    MP4_H264("mp4");

    public final String extension;

    VideoFormat(String extension) {
        this.extension = extension;
    }

    /** The name passed to {@link org.asutarisucu.core.FfmpegCommand#build}. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}

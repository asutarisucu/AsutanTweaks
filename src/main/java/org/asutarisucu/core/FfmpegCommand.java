package org.asutarisucu.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds the ffmpeg command line used by Clear Block Render.
 *
 * Every format reads raw RGBA frames from stdin. Frames come off the GPU
 * bottom-up, so each encoder chain starts with {@code vflip}.
 *
 * MP4 (H.264) has no alpha channel: the frames are laid over a solid
 * background colour with {@code overlay}, and the size is floored to even
 * numbers (yuv420p needs that) by cropping the right and bottom edges.
 */
public final class FfmpegCommand {

    private static final String BLACK = "000000";
    private static final Pattern HEX_COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private FfmpegCommand() {
    }

    /** Floors {@code size} to an even number. */
    public static int evenFloor(int size) {
        return size & ~1;
    }

    /**
     * Turns the MP4 Background setting into six upper-case hex digits without
     * {@code #}. Anything other than {@code #RRGGBB} (after trimming) is black.
     */
    public static String parseBackground(String text) {
        if (text == null) return BLACK;
        String t = text.trim();
        if (!HEX_COLOR.matcher(t).matches()) return BLACK;
        return t.substring(1).toUpperCase(Locale.ROOT);
    }

    /**
     * Frames are captured at fps per real second. Declaring the input at
     * fps*speed makes the same frames span less (or more) time, which is the
     * playback rate. Never below 1 fps.
     */
    public static double inputRate(int fps, double speed) {
        return Math.max(1.0, fps * speed);
    }

    public static List<String> build(String ffmpegPath, String format, int width, int height,
                                     double inputRate, String background, String outputPath) {
        if (format == null) throw new IllegalArgumentException("format is null");
        String rate = String.format(Locale.ROOT, "%.4f", inputRate);

        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegPath == null || ffmpegPath.isBlank() ? "ffmpeg" : ffmpegPath);
        Collections.addAll(cmd,
                "-y",
                "-f", "rawvideo",
                "-pixel_format", "rgba",
                "-video_size", width + "x" + height,
                "-framerate", rate,
                "-i", "-");

        switch (format) {
            case "webm_vp9":
                // libvpx-vp9 at its default deadline encodes far slower than the
                // game produces frames; realtime + cpu-used 8 + row threading keeps up.
                Collections.addAll(cmd,
                        "-vf", "vflip",
                        "-c:v", "libvpx-vp9",
                        "-pix_fmt", "yuva420p",
                        "-b:v", "0",
                        "-crf", "24",
                        "-deadline", "realtime",
                        "-cpu-used", "8",
                        "-row-mt", "1");
                break;
            case "mov_prores":
                Collections.addAll(cmd,
                        "-vf", "vflip",
                        "-c:v", "prores_ks",
                        "-profile:v", "4444",
                        "-pix_fmt", "yuva444p10le");
                break;
            case "mp4_h264": {
                int w = evenFloor(width);
                int h = evenFloor(height);
                String bg = parseBackground(background);
                String filter = "color=c=0x" + bg + ":s=" + w + "x" + h + ":r=" + rate + "[bg];"
                        + "[0:v]vflip,crop=" + w + ":" + h + ":0:0[fg];"
                        + "[bg][fg]overlay=shortest=1,format=yuv420p";
                Collections.addAll(cmd,
                        "-filter_complex", filter,
                        "-c:v", "libx264",
                        "-preset", "veryfast",
                        "-crf", "20",
                        "-pix_fmt", "yuv420p",
                        "-movflags", "+faststart");
                break;
            }
            default:
                throw new IllegalArgumentException("unknown format: " + format);
        }

        cmd.add(outputPath);
        return cmd;
    }
}

package org.asutarisucu.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * 仕様書 .mc-toolkit/specs/cbr-mp4.md の受け入れ条件 U1〜U12。
 */
class FfmpegCommandTest {

    private static final double EPS = 1e-9;

    // ---------------------------------------------------------------- U1

    @Test
    void u1_evenFloor_keepsEvenAndFloorsOdd() {
        assertEquals(64, FfmpegCommand.evenFloor(64));
        assertEquals(64, FfmpegCommand.evenFloor(65));
        assertEquals(1918, FfmpegCommand.evenFloor(1919));
        assertEquals(1920, FfmpegCommand.evenFloor(1920));
        assertEquals(4318, FfmpegCommand.evenFloor(4319));
        assertEquals(4320, FfmpegCommand.evenFloor(4320));
        assertEquals(7678, FfmpegCommand.evenFloor(7679));
        assertEquals(7680, FfmpegCommand.evenFloor(7680));
    }

    // ---------------------------------------------------------------- U2

    @Test
    void u2_parseBackground_validValues() {
        assertEquals("000000", FfmpegCommand.parseBackground("#000000"));
        assertEquals("FF8800", FfmpegCommand.parseBackground("#FF8800"));
        assertEquals("FF8800", FfmpegCommand.parseBackground("#ff8800"));
        assertEquals("A1B2C3", FfmpegCommand.parseBackground("#a1B2c3"));
        assertEquals("00FF00", FfmpegCommand.parseBackground("  #00FF00  "));
    }

    // ---------------------------------------------------------------- U3

    @Test
    void u3_parseBackground_invalidValuesGiveBlack() {
        assertEquals("000000", FfmpegCommand.parseBackground(null));
        assertEquals("000000", FfmpegCommand.parseBackground(""));
        assertEquals("000000", FfmpegCommand.parseBackground("   "));
        assertEquals("000000", FfmpegCommand.parseBackground("#12345"));
        assertEquals("000000", FfmpegCommand.parseBackground("#1234567"));
        assertEquals("000000", FfmpegCommand.parseBackground("#FFFF8800"));
        assertEquals("000000", FfmpegCommand.parseBackground("FF8800"));
        assertEquals("000000", FfmpegCommand.parseBackground("##FF8800"));
        assertEquals("000000", FfmpegCommand.parseBackground("#GG0000"));
        assertEquals("000000", FfmpegCommand.parseBackground("#FF 800"));
        assertEquals("000000", FfmpegCommand.parseBackground("red"));
    }

    // ---------------------------------------------------------------- U4

    @Test
    void u4_inputRate_isFpsTimesSpeedButAtLeastOne() {
        assertEquals(30.0, FfmpegCommand.inputRate(30, 1.0), EPS);
        assertEquals(15.0, FfmpegCommand.inputRate(30, 0.5), EPS);
        assertEquals(60.0, FfmpegCommand.inputRate(30, 2.0), EPS);
        assertEquals(1.5, FfmpegCommand.inputRate(3, 0.5), EPS);
        assertEquals(1.0, FfmpegCommand.inputRate(2, 0.5), EPS);
        assertEquals(1.0, FfmpegCommand.inputRate(1, 0.5), EPS);
    }

    // ---------------------------------------------------------------- U5

    @Test
    void u5_build_mp4_fullCommand() {
        List<String> expected = List.of(
                "ffmpeg", "-y", "-f", "rawvideo", "-pixel_format", "rgba",
                "-video_size", "1920x1080", "-framerate", "30.0000", "-i", "-",
                "-filter_complex",
                "color=c=0xFF8800:s=1920x1080:r=30.0000[bg];[0:v]vflip,crop=1920:1080:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p",
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                "C:/out/a.mp4");
        List<String> actual = FfmpegCommand.build("ffmpeg", "mp4_h264", 1920, 1080, 30.0, "#FF8800", "C:/out/a.mp4");
        assertEquals(25, actual.size());
        assertEquals(expected, actual);
    }

    // ---------------------------------------------------------------- U6

    @Test
    void u6_build_mp4_oddSizeAndInvalidColor() {
        List<String> cmd = FfmpegCommand.build("ffmpeg", "mp4_h264", 1921, 1081, 7.5, "red", "b.mp4");
        assertEquals("1921x1081", after(cmd, "-video_size"));
        assertEquals("7.5000", after(cmd, "-framerate"));
        assertEquals(
                "color=c=0x000000:s=1920x1080:r=7.5000[bg];[0:v]vflip,crop=1920:1080:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p",
                after(cmd, "-filter_complex"));
        assertEquals("b.mp4", cmd.get(cmd.size() - 1));
    }

    @Test
    void u6_build_mp4_onlyWidthOdd() {
        List<String> cmd = FfmpegCommand.build("ffmpeg", "mp4_h264", 65, 64, 45.0, "#00ff00", "c.mp4");
        assertEquals("65x64", after(cmd, "-video_size"));
        assertEquals(
                "color=c=0x00FF00:s=64x64:r=45.0000[bg];[0:v]vflip,crop=64:64:0:0[fg];[bg][fg]overlay=shortest=1,format=yuv420p",
                after(cmd, "-filter_complex"));
    }

    // ---------------------------------------------------------------- U7

    @Test
    void u7_build_webm_unchanged() {
        List<String> expected = List.of(
                "ffmpeg", "-y", "-f", "rawvideo", "-pixel_format", "rgba",
                "-video_size", "65x33", "-framerate", "30.0000", "-i", "-",
                "-vf", "vflip", "-c:v", "libvpx-vp9", "-pix_fmt", "yuva420p",
                "-b:v", "0", "-crf", "24", "-deadline", "realtime",
                "-cpu-used", "8", "-row-mt", "1",
                "a.webm");
        assertEquals(expected, FfmpegCommand.build("ffmpeg", "webm_vp9", 65, 33, 30.0, "#FF8800", "a.webm"));
    }

    @Test
    void u7_build_mov_unchanged() {
        List<String> expected = List.of(
                "ffmpeg", "-y", "-f", "rawvideo", "-pixel_format", "rgba",
                "-video_size", "65x33", "-framerate", "30.0000", "-i", "-",
                "-vf", "vflip", "-c:v", "prores_ks", "-profile:v", "4444",
                "-pix_fmt", "yuva444p10le",
                "a.mov");
        assertEquals(expected, FfmpegCommand.build("ffmpeg", "mov_prores", 65, 33, 30.0, "#FF8800", "a.mov"));
    }

    // ---------------------------------------------------------------- U8

    @Test
    void u8_build_ffmpegPathHead() {
        for (String format : List.of("webm_vp9", "mov_prores", "mp4_h264")) {
            assertEquals("ffmpeg", FfmpegCommand.build(null, format, 1920, 1080, 30.0, "#000000", "o").get(0), format);
            assertEquals("ffmpeg", FfmpegCommand.build("", format, 1920, 1080, 30.0, "#000000", "o").get(0), format);
            assertEquals("ffmpeg", FfmpegCommand.build("   ", format, 1920, 1080, 30.0, "#000000", "o").get(0), format);
            assertEquals("D:/ffmpeg/bin/ffmpeg.exe",
                    FfmpegCommand.build("D:/ffmpeg/bin/ffmpeg.exe", format, 1920, 1080, 30.0, "#000000", "o").get(0), format);
        }
    }

    // ---------------------------------------------------------------- U9

    @Test
    void u9_build_unknownFormatThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> FfmpegCommand.build("ffmpeg", "gif", 1920, 1080, 30.0, "#000000", "o"));
        assertThrows(IllegalArgumentException.class,
                () -> FfmpegCommand.build("ffmpeg", "MP4_H264", 1920, 1080, 30.0, "#000000", "o"));
        assertThrows(IllegalArgumentException.class,
                () -> FfmpegCommand.build("ffmpeg", null, 1920, 1080, 30.0, "#000000", "o"));
    }

    // ---------------------------------------------------------------- U10〜U12

    private static final int IMG_W = 65;
    private static final int IMG_H = 33;
    private static final int FRAMES = 10;

    @Test
    void u10_realFfmpeg_mp4(@TempDir Path dir) throws Exception {
        assumeFfmpegAvailable();
        Path out = encode(dir, "mp4_h264", "mp4");

        Map<String, String> probe = probe(out);
        assertEquals("h264", probe.get("codec_name"));
        assertEquals("64", probe.get("width"));
        assertEquals("32", probe.get("height"));
        assertEquals("yuv420p", probe.get("pix_fmt"));
        assertEquals("10", probe.get("nb_read_frames"));

        byte[] rgba = decodeFirstFrame(out, false);
        int w = 64;
        int h = 32;
        assertEquals(64 * 32 * 4, rgba.length);
        for (int y : new int[]{2, 16, h - 3}) {
            assertPixel(rgba, w, 8, y, new int[]{254, 135, 0, 255}, false);
            assertPixel(rgba, w, 24, y, new int[]{253, 0, 0, 255}, false);
            assertPixel(rgba, w, 40, y, new int[]{126, 65, 129, 255}, false);
            assertPixel(rgba, w, 56, y, new int[]{255, 255, 255, 255}, false);
        }
    }

    @Test
    void u11_realFfmpeg_webm(@TempDir Path dir) throws Exception {
        assumeFfmpegAvailable();
        Path out = encode(dir, "webm_vp9", "webm");

        Map<String, String> probe = probe(out);
        assertEquals("vp9", probe.get("codec_name"));
        assertEquals("65", probe.get("width"));
        assertEquals("33", probe.get("height"));
        assertEquals("10", probe.get("nb_read_frames"));

        byte[] rgba = decodeFirstFrame(out, true);
        int w = 65;
        int h = 33;
        assertEquals(65 * 33 * 4, rgba.length);
        for (int y : new int[]{2, 16, h - 3}) {
            assertPixel(rgba, w, 8, y, new int[]{0, 0, 0, 0}, true);
            assertPixel(rgba, w, 24, y, new int[]{254, 0, 0, 255}, false);
            assertPixel(rgba, w, 40, y, new int[]{0, 0, 255, 129}, false);
            assertPixel(rgba, w, 56, y, new int[]{255, 255, 255, 255}, false);
        }
    }

    @Test
    void u12_realFfmpeg_mov(@TempDir Path dir) throws Exception {
        assumeFfmpegAvailable();
        Path out = encode(dir, "mov_prores", "mov");

        Map<String, String> probe = probe(out);
        assertEquals("prores", probe.get("codec_name"));
        assertEquals("65", probe.get("width"));
        assertEquals("33", probe.get("height"));
        assertEquals("yuva444p12le", probe.get("pix_fmt"));
        assertEquals("10", probe.get("nb_read_frames"));

        byte[] rgba = decodeFirstFrame(out, false);
        int w = 65;
        int h = 33;
        assertEquals(65 * 33 * 4, rgba.length);
        for (int y : new int[]{2, 16, h - 3}) {
            assertPixel(rgba, w, 8, y, new int[]{0, 0, 0, 0}, true);
            assertPixel(rgba, w, 24, y, new int[]{255, 0, 0, 255}, false);
            assertPixel(rgba, w, 40, y, new int[]{0, 0, 255, 129}, false);
            assertPixel(rgba, w, 56, y, new int[]{255, 255, 255, 255}, false);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static String after(List<String> cmd, String key) {
        int i = cmd.indexOf(key);
        assertTrue(i >= 0 && i + 1 < cmd.size(), "missing " + key + " in " + cmd);
        return cmd.get(i + 1);
    }

    /** PATH に ffmpeg と ffprobe があり、どちらも -version が 0 で終わるときだけ続ける。 */
    private static void assumeFfmpegAvailable() throws Exception {
        assumeTrue(onPath("ffmpeg"), "ffmpeg is not on PATH");
        assumeTrue(onPath("ffprobe"), "ffprobe is not on PATH");
        assumeTrue(versionExitCode("ffmpeg") == 0, "ffmpeg -version failed");
        assumeTrue(versionExitCode("ffprobe") == 0, "ffprobe -version failed");
    }

    private static boolean onPath(String program) {
        String path = System.getenv("PATH");
        if (path == null) {
            return false;
        }
        boolean windows = System.getProperty("os.name", "").toLowerCase().startsWith("windows");
        String fileName = windows ? program + ".exe" : program;
        for (String folder : path.split(File.pathSeparator)) {
            if (folder.isEmpty()) {
                continue;
            }
            if (Files.isRegularFile(Path.of(folder.replace("\"", ""), fileName))) {
                return true;
            }
        }
        return false;
    }

    private static int versionExitCode(String program) throws Exception {
        Process p = new ProcessBuilder(program, "-version")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        if (!p.waitFor(30, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            return -1;
        }
        return p.exitValue();
    }

    private static byte[] testFrame() {
        byte[] frame = new byte[IMG_W * IMG_H * 4];
        for (int y = 0; y < IMG_H; y++) {
            for (int x = 0; x < IMG_W; x++) {
                int[] c;
                if (x < 16) {
                    c = new int[]{0, 0, 0, 0};
                } else if (x < 32) {
                    c = new int[]{255, 0, 0, 255};
                } else if (x < 48) {
                    c = new int[]{0, 0, 255, 128};
                } else {
                    c = new int[]{255, 255, 255, 255};
                }
                int o = (y * IMG_W + x) * 4;
                for (int k = 0; k < 4; k++) {
                    frame[o + k] = (byte) c[k];
                }
            }
        }
        return frame;
    }

    private static Path encode(Path dir, String format, String ext) throws Exception {
        Path out = dir.resolve("out." + ext);
        List<String> cmd = FfmpegCommand.build("ffmpeg", format, IMG_W, IMG_H, 30.0, "#FF8800", out.toString());
        Process p = new ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start();
        byte[] frame = testFrame();
        try (OutputStream stdin = p.getOutputStream()) {
            for (int i = 0; i < FRAMES; i++) {
                stdin.write(frame);
            }
        }
        boolean finished = p.waitFor(60, TimeUnit.SECONDS);
        if (!finished) {
            p.destroyForcibly();
        }
        assertTrue(finished, "ffmpeg did not finish within 60 s: " + cmd);
        assertEquals(0, p.exitValue(), "ffmpeg exit code: " + cmd);
        assertTrue(Files.isRegularFile(out), "output not written: " + out);
        return out;
    }

    private static Map<String, String> probe(Path out) throws Exception {
        Process p = new ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0", "-count_frames",
                "-show_entries", "stream=codec_name,width,height,pix_fmt,nb_read_frames",
                "-of", "default=noprint_wrappers=1", out.toString())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        byte[] stdout;
        try (InputStream in = p.getInputStream()) {
            stdout = in.readAllBytes();
        }
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "ffprobe did not finish");
        assertEquals(0, p.exitValue(), "ffprobe exit code");
        Map<String, String> map = new HashMap<>();
        for (String line : new String(stdout, StandardCharsets.UTF_8).split("\\R")) {
            String t = line.trim();
            int eq = t.indexOf('=');
            if (eq > 0) {
                map.put(t.substring(0, eq), t.substring(eq + 1));
            }
        }
        return map;
    }

    private static byte[] decodeFirstFrame(Path out, boolean vp9Decoder) throws Exception {
        List<String> cmd = new ArrayList<>(Arrays.asList("ffmpeg", "-v", "error"));
        if (vp9Decoder) {
            cmd.addAll(List.of("-c:v", "libvpx-vp9"));
        }
        cmd.addAll(List.of("-i", out.toString(), "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgba", "-"));
        Process p = new ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        p.getOutputStream().close();
        byte[] stdout;
        try (InputStream in = p.getInputStream()) {
            stdout = in.readAllBytes();
        }
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "ffmpeg decode did not finish");
        assertEquals(0, p.exitValue(), "ffmpeg decode exit code: " + cmd);
        return stdout;
    }

    /**
     * 画素 (x, y) の各チャンネルが期待の値との差 3 以内であること。
     * exactZeroAlpha が true のときは、アルファがちょうど 0 であることも見る。
     */
    private static void assertPixel(byte[] rgba, int width, int x, int y, int[] expected, boolean exactZeroAlpha) {
        int o = (y * width + x) * 4;
        int[] actual = new int[4];
        for (int k = 0; k < 4; k++) {
            actual[k] = rgba[o + k] & 0xFF;
        }
        String where = "pixel (" + x + ", " + y + ") expected " + Arrays.toString(expected)
                + " but was " + Arrays.toString(actual);
        for (int k = 0; k < 4; k++) {
            assertTrue(Math.abs(actual[k] - expected[k]) <= 3, where);
        }
        if (exactZeroAlpha) {
            assertEquals(0, actual[3], where);
        }
    }
}

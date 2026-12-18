package com.dialogues.client;

import net.minecraft.client.sounds.JOrbisAudioStream;
import com.mojang.logging.LogUtils;
import com.dialogues.DialoguesMod;
import com.dialogues.config.DialoguesConfig;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.BufferUtils;
import org.slf4j.Logger;

import javax.sound.sampled.AudioFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public class CustomVoiceSoundManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    public static final int MAX_FILE_BYTES = 131072;
    private static final int MAX_PCM_BYTES = 192000;
    private static final int MAX_CACHE_ENTRIES = 32;
    public static final ResourceLocation CUSTOM_SOUND_LOC = ResourceLocation.fromNamespaceAndPath(DialoguesMod.MOD_ID, "custom_voice");

    private static final Map<String, DecodedAudio> BUFFER_CACHE = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, DecodedAudio> eldest) {
            if (size() > MAX_CACHE_ENTRIES) {
                return true;
            }
            return false;
        }
    };

    private static final Map<UUID, byte[]> REMOTE_PLAYER_OGG = new ConcurrentHashMap<>();
    private static volatile byte[] localCachedBytes = null;
    private static volatile String localCachedName = "";
    private static volatile long localCachedMtime = -1L;

    public static Path getSoundsDir() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("dialogues").resolve("sounds");
        try { Files.createDirectories(dir); } catch (IOException ignored) {}
        return dir;
    }

    public static void openSoundsFolder() {
        invalidateOggCache();
        Util.getPlatform().openFile(getSoundsDir().toFile());
    }

    public static String sanitizeFileName(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty() || s.contains("/") || s.contains("\\") || s.contains("..")) return "";
        if (!s.toLowerCase(Locale.ROOT).endsWith(".ogg")) return "";
        return s.length() <= 64 ? s : "";
    }

    private static volatile List<String> cachedOggList = null;
    private static boolean wasWindowActive = true;

    public static void invalidateOggCache() {
        cachedOggList = null;
    }

    public static List<String> listLocalOggFiles() {
        Minecraft mc = Minecraft.getInstance();
        boolean active = mc != null && mc.isWindowActive();
        if (active && !wasWindowActive) {
            cachedOggList = null;
        }
        wasWindowActive = active;
        if (cachedOggList != null) return cachedOggList;

        Path dir = getSoundsDir();
        java.util.Set<String> set = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Path d : new Path[]{dir, FMLPaths.CONFIGDIR.get().resolve("roselogues").resolve("sounds")}) {
            if (Files.isDirectory(d)) {
                try (Stream<Path> st = Files.list(d)) {
                    st.filter(Files::isRegularFile).forEach(f -> {
                        String name = sanitizeFileName(f.getFileName().toString());
                        if (!name.isEmpty()) set.add(name);
                    });
                } catch (IOException ignored) {}
            }
        }
        cachedOggList = List.copyOf(set);
        return cachedOggList;
    }
    public static boolean isValidOggHeader(byte[] data) {
        if (data == null || data.length < 32 || data.length > MAX_FILE_BYTES) return false;
        int scan = Math.min(64, data.length - 4);
        for (int i = 0; i <= scan; i++) {
            if (data[i] == 'O' && data[i + 1] == 'g' && data[i + 2] == 'g' && data[i + 3] == 'S') return true;
        }
        return false;
    }
    public static byte[] loadLocalOggBytes(String fileName) {
        String clean = sanitizeFileName(fileName);
        if (clean.isEmpty()) return null;
        Path file = getSoundsDir().resolve(clean);
        try {
            if (!Files.isRegularFile(file)) return null;
            long size = Files.size(file);
            if (size < 32 || size > MAX_FILE_BYTES) return null;
            long mtime = Files.getLastModifiedTime(file).toMillis();
            if (clean.equals(localCachedName) && mtime == localCachedMtime && localCachedBytes != null) {
                return localCachedBytes;
            }
            byte[] bytes = Files.readAllBytes(file);
            if (!isValidOggHeader(bytes)) return null;
            localCachedName = clean;
            localCachedMtime = mtime;
            localCachedBytes = bytes;
            return bytes;
        } catch (IOException e) {
            return null;
        }
    }

    public static void setRemoteOgg(UUID playerId, byte[] oggBytes) {
        if (playerId == null) return;
        if (oggBytes == null || !isValidOggHeader(oggBytes)) {
            REMOTE_PLAYER_OGG.remove(playerId);
            invalidateKey("remote:" + playerId);
        } else {
            REMOTE_PLAYER_OGG.put(playerId, oggBytes);
            invalidateKey("remote:" + playerId);
        }
    }

    public static synchronized void invalidateKey(String key) {
        BUFFER_CACHE.remove(key);
    }

    public static synchronized void clearAll() {
        REMOTE_PLAYER_OGG.clear();
        BUFFER_CACHE.clear();
        localCachedBytes = null;
        localCachedName = "";
        localCachedMtime = -1L;
    }

    private record DecodedAudio(ByteBuffer data, AudioFormat format) {}

    private static synchronized DecodedAudio getOrDecodeBuffer(String cacheKey, byte[] oggBytes) {
        if (!isValidOggHeader(oggBytes)) return null;
        DecodedAudio existing = BUFFER_CACHE.get(cacheKey);
        if (existing != null) return existing;
        try (JOrbisAudioStream stream = new JOrbisAudioStream(new ByteArrayInputStream(oggBytes))) {
            AudioFormat fmt = stream.getFormat();
            ByteBuffer pcm = stream.read(MAX_PCM_BYTES);
            if (pcm == null || pcm.remaining() <= 0) return null;
            int len = Math.min(pcm.remaining(), MAX_PCM_BYTES);
            ByteBuffer copy = BufferUtils.createByteBuffer(len);
            int oldLimit = pcm.limit();
            pcm.limit(pcm.position() + len);
            copy.put(pcm);
            pcm.limit(oldLimit);
            copy.flip();
            DecodedAudio sb = new DecodedAudio(copy, fmt);
            BUFFER_CACHE.put(cacheKey, sb);
            return sb;
        } catch (Throwable t) {
            LOGGER.warn("Dialogues!: invalid custom ogg for {}", cacheKey);
            return null;
        }
    }

    private static volatile String selectedCustomOgg = loadSavedSelection();

    private static String loadSavedSelection() {
        try {
            Path p = getSoundsDir().getParent().resolve("selected_voice.txt");
            if (Files.isRegularFile(p)) return sanitizeFileName(Files.readString(p, StandardCharsets.UTF_8));
        } catch (Throwable ignored) {}
        return "";
    }

    public static String getSelectedCustomFile() {
        return sanitizeFileName(selectedCustomOgg);
    }

    public static void setSelectedCustomFile(String fileName) {
        selectedCustomOgg = sanitizeFileName(fileName);
        try {
            Path p = getSoundsDir().getParent().resolve("selected_voice.txt");
            Files.createDirectories(p.getParent());
            Files.writeString(p, selectedCustomOgg, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {}
    }

    public static boolean tryPlayCustomVoice(Minecraft mc, UUID speakerId, String customFileHint, float pitch, float volume) {
        if (mc == null || speakerId == null || volume <= 0.001f) return false;
        boolean isSelf = (mc.player == null) || speakerId.equals(mc.player.getUUID());
        byte[] ogg;
        if (isSelf) {
            String cfgFile = sanitizeFileName(customFileHint != null ? customFileHint : getSelectedCustomFile());
            if (cfgFile.isEmpty()) return false;
            ogg = loadLocalOggBytes(cfgFile);
        } else {
            if (!DialoguesConfig.CLIENT.allowNetworkCustomVoices.get()) return false;
            ogg = REMOTE_PLAYER_OGG.get(speakerId);
        }
        if (!isValidOggHeader(ogg)) return false;
        mc.getSoundManager().play(new RawOggSoundInstance(ogg, pitch, volume));
        return true;
    }

    private static final class RawOggSoundInstance extends net.minecraft.client.resources.sounds.AbstractSoundInstance {
        private final byte[] oggBytes;

        RawOggSoundInstance(byte[] oggBytes, float pitch, float volume) {
            super(CUSTOM_SOUND_LOC, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.volume = volume;
            this.pitch = pitch;
            this.attenuation = Attenuation.NONE;
            this.relative = true;
            this.looping = false;
            this.delay = 0;
            this.oggBytes = oggBytes;
            this.sound = new Sound(CUSTOM_SOUND_LOC, ConstantFloat.of(1.0f), ConstantFloat.of(1.0f), 1, Sound.Type.FILE, true, false, 16);
        }

        @Override
        public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            net.minecraft.client.sounds.WeighedSoundEvents weighed = new net.minecraft.client.sounds.WeighedSoundEvents(CUSTOM_SOUND_LOC, null);
            weighed.addSound(this.sound);
            return weighed;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return new NoteBlockLengthAudioStream(new JOrbisAudioStream(new ByteArrayInputStream(oggBytes)));
                } catch (Exception e) {
                    LOGGER.warn("Dialogues!: failed to stream custom ogg", e);
                    return new EmptyAudioStream();
                }
            }, Util.backgroundExecutor());
        }
    }

    private static final class NoteBlockLengthAudioStream implements AudioStream {
        private final AudioStream delegate;
        private final AudioFormat format;
        private final int maxBytes;
        private int bytesRead = 0;

        NoteBlockLengthAudioStream(AudioStream delegate) {
            this.delegate = delegate;
            this.format = delegate.getFormat();
            int frameSize = Math.max(2, format.getFrameSize());
            float sampleRate = format.getSampleRate() > 0 ? format.getSampleRate() : 44100f;
            int rawLimit = (int) (sampleRate * frameSize * 0.22f);
            this.maxBytes = Math.max(frameSize, (rawLimit / frameSize) * frameSize);
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            int rem = maxBytes - bytesRead;
            if (rem <= 0) {
                return BufferUtils.createByteBuffer(0);
            }
            ByteBuffer buf = delegate.read(Math.min(size, rem));
            if (buf.remaining() > rem) {
                buf.limit(buf.position() + rem);
            }
            int take = buf.remaining();
            int fadeWindow = Math.max(2, maxBytes / 6);
            int fadeStart = maxBytes - fadeWindow;
            if (bytesRead + take > fadeStart && take >= 2) {
                for (int i = 0; i + 1 < take; i += 2) {
                    int pos = bytesRead + i;
                    if (pos > fadeStart) {
                        float gain = Math.max(0.0f, 1.0f - (float) (pos - fadeStart) / fadeWindow);
                        short sample = buf.getShort(buf.position() + i);
                        buf.putShort(buf.position() + i, (short) (sample * gain));
                    }
                }
            }
            bytesRead += take;
            return buf;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }

    private static final class EmptyAudioStream implements AudioStream {
        private static final AudioFormat FMT = new AudioFormat(44100f, 16, 1, true, false);
        @Override public AudioFormat getFormat() { return FMT; }
        @Override public ByteBuffer read(int size) { return BufferUtils.createByteBuffer(0); }
        @Override public void close() {}
    }
}
package com.puddingkc.playeremotesbridge.protocol;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;

/** PlayerEmotes v5 payloads, without any loader-specific envelope. */
public final class Protocol {
    public static final int VERSION = 5;
    private static final int MAX_ID = 256;
    private static final int MAX_NAME = 64;
    private static final int MAX_PROPS = 8;
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");

    private Protocol() {}

    public sealed interface Request {}
    public record Play(int sequence, String emote, String animation, Options options) implements Request {}
    public record Stop() implements Request {}
    public record Hello(boolean acceptRequests) implements Request {}
    public record Sync(int sequence, UUID target) implements Request {}
    public record PartnerStart(int sequence, String emote, PartnerSpec spec, Options options, String name) implements Request {}
    public record Accept() implements Request {}
    public record PartnerSpec(String intro, String action, String partnerAction, float distance) {}

    // Ordinals are part of the v5 protocol.
    public enum Denial { DISABLED, NOT_ALLOWED, COOLDOWN, SYNC_FAILED }
    public enum StatusCode { REQUEST_SENT, WAITING_OPEN, REQUEST_EXPIRED, PARTNER_LEFT, NO_PARTNER, GET_CLOSER, NOT_ALLOWED }

    /** Unknown versions and unsupported packet types are ignored. Invalid known packets are rejected. */
    public static Request decode(byte[] data) throws IOException {
        Input in = new Input(ByteBuffer.wrap(data));
        try {
            if (in.u8() != VERSION) return null;
            Request request = switch (in.u8()) {
                case 0 -> new Play(in.varInt(), in.id(), in.id(), in.options());
                case 1 -> new Stop();
                case 2 -> new Hello(!in.buffer.hasRemaining() || in.flag());
                case 3 -> new Sync(in.varInt(), new UUID(in.buffer.getLong(), in.buffer.getLong()));
                case 5 -> new PartnerStart(in.varInt(), in.id(), in.spec(), in.options(), shorten(in.text(MAX_NAME * 4)));
                case 6 -> new Accept();
                default -> null;
            };
            if (request != null && in.buffer.hasRemaining()) throw new IOException("Trailing payload bytes");
            return request;
        } catch (BufferUnderflowException e) {
            throw new IOException("Truncated PlayerEmotes payload", e);
        }
    }

    /** Retains only the validated options segment, never the original network buffer. */
    public static final class Options {
        public static final Options DEFAULT = new Options(new byte[]{1, 3, 4}, 0);
        private static final int SOUND = 2, PROP = 4, PROPS = 16;
        private static final int HEADER = 3; // flags, blend in, blend out
        private final byte[] data;
        private final int soundBytes;

        private Options(byte[] data, int soundBytes) {
            this.data = data;
            this.soundBytes = soundBytes;
        }

        public Options withoutSound() {
            if (soundBytes == 0) return this;
            byte[] muted = Arrays.copyOf(data, data.length - soundBytes);
            muted[0] &= ~SOUND;
            System.arraycopy(data, HEADER + soundBytes, muted, HEADER, muted.length - HEADER);
            return new Options(muted, 0);
        }
    }

    private record Input(ByteBuffer buffer) {
        int u8() {
            return Byte.toUnsignedInt(buffer.get());
        }

        boolean flag() throws IOException {
            int value = u8();
            if (value > 1) throw new IOException("Invalid flag");
            return value == 1;
        }

        int varInt() throws IOException {
            int value = 0;
            for (int shift = 0; shift <= 28; shift += 7) {
                int next = u8();
                if (shift == 28 && next > 15) throw new IOException("VarInt overflow");
                value |= (next & 127) << shift;
                if (next < 128) return value;
            }
            throw new IOException("Invalid VarInt");
        }

        String text(int limit) throws IOException {
            int size = varInt();
            if (size < 0 || size > limit * 3 || size > buffer.remaining()) throw new IOException("Invalid string size");
            ByteBuffer utf = buffer.slice(buffer.position(), size);
            String result = StandardCharsets.UTF_8.newDecoder().decode(utf).toString();
            if (result.length() > limit) throw new IOException("String too long");
            buffer.position(buffer.position() + size);
            return result;
        }

        String id() throws IOException {
            String id = text(MAX_ID);
            if (!RESOURCE_ID.matcher(id).matches()) throw new IOException("Invalid resource identifier");
            return id;
        }

        float finite() throws IOException {
            float value = buffer.getFloat();
            if (!Float.isFinite(value)) throw new IOException("Non-finite value");
            return value;
        }

        PartnerSpec spec() throws IOException {
            return new PartnerSpec(id(), id(), id(), Math.clamp(finite(), 0f, 4f));
        }

        Options options() throws IOException {
            int start = buffer.position();
            int flags = u8();
            int soundBytes = getSoundBytes(flags);
            if ((flags & Options.PROP) != 0) {
                id();
                if (u8() > 2) throw new IOException("Invalid hand");
            }
            if ((flags & Options.PROPS) != 0) {
                int count = u8();
                if (count > MAX_PROPS) throw new IOException("Too many animated props");
                for (int i = 0; i < count; i++) animatedProp(i);
            }
            return new Options(Arrays.copyOfRange(buffer.array(), start, buffer.position()), soundBytes);
        }

        private int getSoundBytes(int flags) throws IOException {
            if ((flags & ~31) != 0) throw new IOException("Unknown option flags");
            buffer.getShort(); // two unsigned blend durations
            int soundStart = buffer.position();
            if ((flags & Options.SOUND) != 0) {
                id();
                float volume = finite(), pitch = finite(), range = finite();
                if (volume < 0 || volume > 1 || pitch < 0.5f || pitch > 2 || range < 1 || range > 16) {
                    throw new IOException("Invalid sound settings");
                }
            }
            return buffer.position() - soundStart;
        }

        private void animatedProp(int index) throws IOException {
            text(64); // bone
            int source = u8(), attach = u8(), display = u8();
            if (source > 5 || attach > 4 || display > 5) throw new IOException("Invalid prop type");
            if (flag()) {
                int parent = buffer.get();
                if (parent < -1 || parent >= index) throw new IOException("Invalid prop parent");
                finite(); // pivot x, y, z
                finite();
                finite();
            }
            if (source == 0) id(); // fixed item
        }
    }

    public static byte[] remotePlay(UUID player, String animation, Options options, int elapsedTicks, long gameTime) {
        return encode(0, out -> {
            out.uuid(player);
            out.text(animation);
            out.playback(options, elapsedTicks, gameTime);
        });
    }

    public static byte[] remoteStop(UUID player, long gameTime) {
        return encode(1, out -> {
            out.uuid(player);
            out.writeLong(gameTime);
        });
    }

    public static byte[] denied(int sequence, Denial reason) {
        return encode(2, out -> {
            out.varInt(sequence);
            out.writeByte(reason.ordinal());
        });
    }

    public static byte[] rules(int cooldownTicks, boolean sync, boolean partner) {
        return encode(3, out -> {
            out.varInt(cooldownTicks);
            out.writeByte((sync ? 1 : 0) | (partner ? 2 : 0));
        });
    }

    public static byte[] partnerPlay(int id, UUID starter, UUID partner, double x, double y, double z, float yaw,
                              float distance, String starterAnimation, String partnerAnimation, Options options,
                              int elapsedTicks, long gameTime) {
        return encode(6, out -> {
            out.varInt(id);
            out.uuid(starter);
            out.uuid(partner);
            out.writeDouble(x);
            out.writeDouble(y);
            out.writeDouble(z);
            out.writeFloat(yaw);
            out.writeFloat(distance);
            out.text(starterAnimation);
            out.text(partnerAnimation);
            out.playback(options, elapsedTicks, gameTime);
        });
    }

    public static byte[] partnerEnd(int id, UUID starter, UUID partner, long gameTime) {
        return encode(7, out -> {
            out.varInt(id);
            out.uuid(starter);
            out.uuid(partner);
            out.writeLong(gameTime);
        });
    }

    public static byte[] request(UUID starter, String starterName, String emote, String emoteName, int seconds) {
        return encode(8, out -> {
            out.uuid(starter);
            out.text(shorten(starterName));
            out.text(emote);
            out.text(shorten(emoteName));
            out.varInt(seconds);
        });
    }

    public static byte[] requestCancel(UUID starter) {
        return encode(9, out -> out.uuid(starter));
    }

    public static byte[] status(StatusCode code, String name) {
        return encode(10, out -> {
            out.writeByte(code.ordinal());
            out.text(shorten(name));
        });
    }

    private static String shorten(String name) {
        if (name.length() <= MAX_NAME) return name;
        int end = Character.isHighSurrogate(name.charAt(MAX_NAME - 1)) ? MAX_NAME - 1 : MAX_NAME;
        return name.substring(0, end);
    }

    @FunctionalInterface
    private interface Payload {
        void write(Output out) throws IOException;
    }

    private static byte[] encode(int type, Payload body) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Output out = new Output(bytes)) {
            out.writeByte(VERSION);
            out.writeByte(type);
            body.write(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static final class Output extends DataOutputStream {
        Output(ByteArrayOutputStream bytes) {
            super(bytes);
        }

        void varInt(int value) throws IOException {
            while ((value & ~127) != 0) {
                writeByte((value & 127) | 128);
                value >>>= 7;
            }
            writeByte(value);
        }

        void uuid(UUID value) throws IOException {
            writeLong(value.getMostSignificantBits());
            writeLong(value.getLeastSignificantBits());
        }

        void text(String value) throws IOException {
            byte[] utf = value.getBytes(StandardCharsets.UTF_8);
            varInt(utf.length);
            write(utf);
        }

        void playback(Options options, int elapsedTicks, long gameTime) throws IOException {
            write(options.data);
            varInt(Math.max(0, elapsedTicks));
            writeLong(gameTime);
        }
    }
}

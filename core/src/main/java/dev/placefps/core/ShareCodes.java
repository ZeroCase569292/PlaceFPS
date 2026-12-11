package dev.placefps.core;

import com.google.gson.JsonParseException;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Turns a profile into a short copy-paste code ("PFPS1.xxxx") and back. */
public final class ShareCodes {
    public static final String PREFIX = "PFPS1.";
    private static final int MAX_BYTES = 256 * 1024;

    private ShareCodes() {}

    public static String export(Profile p) {
        Profile copy = p.duplicate(p.name);
        copy.id = "shared";
        copy.builtIn = false;
        byte[] json = Config.GSON.toJson(copy).getBytes(StandardCharsets.UTF_8);
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        d.setInput(json);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /** @throws IllegalArgumentException with a user-readable message if the code is not valid */
    public static Profile importCode(String code) {
        if (code == null) throw new IllegalArgumentException("Empty code");
        String c = code.trim().replaceAll("\\s+", "");
        if (!c.startsWith(PREFIX)) throw new IllegalArgumentException("Not a PlaceFPS code (should start with " + PREFIX + ")");
        byte[] packed;
        try {
            packed = Base64.getUrlDecoder().decode(c.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Code is damaged (bad characters)");
        }
        Inflater inf = new Inflater();
        inf.setInput(packed);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) throw new IllegalArgumentException("Code is incomplete");
                out.write(buf, 0, n);
                if (out.size() > MAX_BYTES) throw new IllegalArgumentException("Code is too large");
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Code is damaged");
        } finally {
            inf.end();
        }
        Profile p;
        try {
            p = Config.GSON.fromJson(out.toString(StandardCharsets.UTF_8), Profile.class);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Code does not contain a profile");
        }
        if (p == null) throw new IllegalArgumentException("Code does not contain a profile");
        p.id = Profile.newId();
        p.builtIn = false;
        return p.sanitize();
    }
}

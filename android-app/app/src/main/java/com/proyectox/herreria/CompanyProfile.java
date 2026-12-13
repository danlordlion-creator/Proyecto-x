package com.proyectox.herreria;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Datos de la empresa (logo, nombre, eslogan, telefono) que salen en los dos PDF. */
public final class CompanyProfile {

    private static final String PREFS = "proyectox_company";
    private static final String LOGO_FILE = "company_logo.png";

    public String name = "";
    public String slogan = "";
    public String phone = "";
    public Bitmap logo;

    public boolean hasText() {
        return !name.isEmpty() || !slogan.isEmpty() || !phone.isEmpty();
    }

    public static CompanyProfile load(Context ctx) {
        CompanyProfile p = new CompanyProfile();
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            p.name = sp.getString("name", "").trim();
            p.slogan = sp.getString("slogan", "").trim();
            p.phone = sp.getString("phone", "").trim();
            File f = logoFile(ctx);
            if (f.exists()) p.logo = BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Exception ignored) {
        }
        return p;
    }

    public static void saveText(Context ctx, String name, String slogan, String phone) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("name", name == null ? "" : name.trim())
                .putString("slogan", slogan == null ? "" : slogan.trim())
                .putString("phone", phone == null ? "" : phone.trim())
                .apply();
    }

    public static boolean saveLogo(Context ctx, Bitmap bmp) {
        if (bmp == null) return false;
        try (FileOutputStream fos = new FileOutputStream(logoFile(ctx))) {
            return bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } catch (Exception e) {
            return false;
        }
    }

    public static void deleteLogo(Context ctx) {
        File f = logoFile(ctx);
        if (f.exists()) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Lee una imagen del almacenamiento y la reduce (maximo maxSide px) para que el PDF no pese de mas. */
    public static Bitmap decodeScaled(Context ctx, Uri uri, int maxSide) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int sample = 1;
            while ((bounds.outWidth / sample) > maxSide * 2 || (bounds.outHeight / sample) > maxSide * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in2 = ctx.getContentResolver().openInputStream(uri)) {
                if (in2 == null) return null;
                bmp = BitmapFactory.decodeStream(in2, null, opts);
            }
            if (bmp == null) return null;

            int w = bmp.getWidth();
            int h = bmp.getHeight();
            int big = Math.max(w, h);
            if (big > maxSide) {
                float k = maxSide / (float) big;
                bmp = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
            }
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private static File logoFile(Context ctx) {
        return new File(ctx.getFilesDir(), LOGO_FILE);
    }
}



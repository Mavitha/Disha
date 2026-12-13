package com.disha.bike;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * The rider's own photo of the bike, kept in the app's private files (not the gallery) so it is still
 * there if the original is deleted, and ready to be converted for the cluster later.
 * Saved as a JPEG, upright, at most MAX_SIDE pixels on its longest side.
 */
public final class BikePhoto {
    private BikePhoto() {}

    static final String NAME = "bike_photo.jpg";
    /** Big enough for any screen the cluster might take; small enough to stay well under a megabyte or two. */
    static final int MAX_SIDE = 1600;

    public static File file(Context c) { return new File(c.getFilesDir(), NAME); }

    public static boolean exists(Context c) { return file(c).length() > 0; }

    /**
     * Copies the picked image in, scaled down and turned upright (ImageDecoder applies the camera's
     * rotation). Slow for big photos: call it off the main thread. Writes to a temporary file first,
     * so a failed copy leaves the old photo as it was.
     */
    public static void save(Context c, Uri from) throws IOException {
        Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), from), (d, info, src) -> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight(), longest = Math.max(w, h);
            if (longest > MAX_SIDE) {
                float k = MAX_SIDE / (float) longest;
                d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
            }
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);   // so it can be compressed
        });
        File tmp = new File(c.getFilesDir(), NAME + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 90, out)) throw new IOException("could not encode the photo");
        } finally {
            b.recycle();
        }
        if (!tmp.renameTo(file(c))) {
            tmp.delete();
            throw new IOException("could not save the photo");
        }
        BikeService.log("Bike photo saved (" + file(c).length() / 1024 + " KB)");
    }

    /** The photo at about `px` on its shorter side (for the small picture in Settings), or null if there is none. */
    public static Bitmap thumbnail(Context c, int px) {
        File f = file(c);
        if (f.length() == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int shorter = Math.min(o.outWidth, o.outHeight), sample = 1;
        while (shorter / (sample * 2) >= px) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    public static void remove(Context c) {
        if (file(c).delete()) BikeService.log("Bike photo removed");
    }
}

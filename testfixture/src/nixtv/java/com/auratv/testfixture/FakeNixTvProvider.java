package com.auratv.testfixture;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * Faux NixTV pour vérifier NixTV Home sur l'émulateur (jamais sur une vraie télé).
 *
 * Les programmes changent toutes les 3 minutes, calées sur l'horloge, et le fournisseur ne prévient
 * jamais le lanceur (comme un NixTV gelé en arrière-plan) : l'accueil doit relire de lui-même à la
 * fin du programme affiché.
 */
public class FakeNixTvProvider extends ContentProvider {
    private static final long SLOT = 3 * 60_000L;
    private static final String[] CHANNELS = {"Horizon", "Cinéma Club", "Sport Arena"};
    private static final String[] COLS = {"_id", "kind", "title", "subtitle", "description", "next",
        "start_ms", "end_ms", "position_ms", "duration_ms", "target"};

    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        long now = System.currentTimeMillis();
        long slot = now / SLOT;
        long start = slot * SLOT, end = start + SLOT;
        String path = uri.getLastPathSegment();
        if ("info".equals(path)) {
            MatrixCursor c = new MatrixCursor(new String[]{"version"});
            c.addRow(new Object[]{2});
            return c;
        }
        MatrixCursor c = new MatrixCursor(COLS);
        if ("channels".equals(path)) {
            for (int i = 0; i < CHANNELS.length; i++) {
                c.addRow(new Object[]{i + 1L, "chaine", CHANNELS[i], "Programme " + (slot % 1000) + "-" + i,
                    "Résumé du programme.", "Programme " + ((slot + 1) % 1000) + "-" + i,
                    start, end, null, null, "chaine:" + (100 + i)});
            }
        } else if ("live".equals(path)) {
            c.addRow(new Object[]{1L, "match", "Lyon – Marseille", "Championnat", null, "Sport Arena",
                now - 30 * 60_000L, now + 60 * 60_000L, null, null, "chaine:102"});
        } else if ("resume".equals(path)) {
            c.addRow(new Object[]{1L, "film", "Nuit Polaire", null, "Une station isolée.", null,
                null, null, 30 * 60_000L, 102 * 60_000L, "film:500"});
        } else {
            return null;
        }
        return c;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}

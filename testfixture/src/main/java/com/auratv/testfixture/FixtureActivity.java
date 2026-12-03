package com.auratv.testfixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Shows the launcher entry's label; every alias in the manifest points here. */
public class FixtureActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView t = new TextView(this);
        // Faux NixTV : ce que NixTV Home a demandé d'ouvrir (extras du contrat).
        String kind = getIntent().getStringExtra("nixtv_ouvrir_type");
        String target = getIntent().getStringExtra("nixtv_ouvrir_id");
        t.setText(kind == null ? getTitle() : getTitle() + "\nouvrir " + kind + " " + target);
        t.setTextSize(32f);
        setContentView(t);
    }
}

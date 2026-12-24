/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

/** r72 item 46: stands in for an installed video player; records what it was handed and closes. */
public class StubLiveActivity extends Activity {
    public static volatile String lastUri = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent i = getIntent();
        lastUri = i.getData() == null ? "" : i.getData().toString();
        Log.i("R72LIVE", "STUB got " + lastUri + " type=" + i.getType());
        setResult(RESULT_CANCELED);
        finish();
    }
}

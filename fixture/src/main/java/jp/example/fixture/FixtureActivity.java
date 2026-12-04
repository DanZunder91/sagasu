package jp.example.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Shows which launcher entry was opened, so a launch from Sagasu can be checked. */
public class FixtureActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setTextSize(32);
        text.setPadding(48, 240, 48, 48);
        text.setText("Opened: " + getIntent().getComponent().getShortClassName());
        setContentView(text);
    }
}

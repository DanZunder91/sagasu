package app.sagasu.names;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Behind every slot icon: opens the app that the slot stands for and closes at once. Which app is
 * listed in assets/targets.txt, one "S07<tab>package/activity" line per slot in use.
 */
public class Open extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ComponentName target = null;
        try {
            String alias = getIntent().getComponent().getClassName();
            target = targetOf(alias.substring(alias.lastIndexOf('.') + 1));
            if (target != null) {
                startActivity(new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(target)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            }
        } catch (Exception e) {
            target = null;
        }
        if (target == null) {
            Toast.makeText(this, "This app is no longer installed. Update the phone search in Sagasu.",
                    Toast.LENGTH_LONG).show();
        }
        finish();
    }

    private ComponentName targetOf(String slot) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(getAssets().open("targets.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0 && line.substring(0, tab).equals(slot)) {
                    return ComponentName.unflattenFromString(line.substring(tab + 1));
                }
            }
        }
        return null;
    }
}

package juloo.keyboard2.art;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;
import juloo.keyboard2.R;

/** Invisible activity that asks for a font file, a keyboard can't do it. */
public final class FontImportActivity extends Activity
{
  @Override
  public void onCreate(Bundle state)
  {
    super.onCreate(state);
    if (state != null)
      return;
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.setType("*/*"); // Fonts often have an unknown type
    try { startActivityForResult(i, 1); }
    catch (Exception _e) { done(R.string.picture_font_failed); }
  }

  void done(int msg)
  {
    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    finish();
  }

  @Override
  protected void onActivityResult(int req, int res, Intent data)
  {
    super.onActivityResult(req, res, data);
    if (res != RESULT_OK || data == null || data.getData() == null)
    {
      finish();
      return;
    }
    String id = Fonts.add(this, data.getData(), name_of(data.getData()));
    if (id != null)
      getSharedPreferences(PictureTextView.PREFS, MODE_PRIVATE).edit()
        .putString("font", id).apply();
    done(id == null ? R.string.picture_font_failed : R.string.picture_font_added);
  }

  String name_of(Uri uri)
  {
    try
    {
      Cursor c = getContentResolver().query(uri,
          new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null);
      try { if (c.moveToFirst() && c.getString(0) != null) return c.getString(0); }
      finally { c.close(); }
    }
    catch (Exception _e) {}
    return "font.ttf";
  }
}

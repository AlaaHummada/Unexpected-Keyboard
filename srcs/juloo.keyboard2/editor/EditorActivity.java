package juloo.keyboard2.editor;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.WindowManager;
import android.widget.Toast;
import juloo.keyboard2.R;

/** The text editor, fullscreen. */
public final class EditorActivity extends Activity implements EditorPanel.Host
{
  static final int REQ_OPEN = 1, REQ_SAVE = 2, REQ_PDF = 3;
  /** Actions asked by the small window, which can't start them. */
  static final String EXTRA_DO = "do";
  static final String DO_OPEN = "open", DO_SAVE = "save", DO_MINI = "mini", DO_PDF = "pdf",
    DO_FONT = "font";

  EditorPanel _panel;
  /** Waiting for the user to allow the small window. */
  boolean _asked_permission = false;

  @Override
  public void onCreate(Bundle state)
  {
    super.onCreate(state);
    MiniEditor.dismiss_shown();
    getWindow().setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    _panel = new EditorPanel(this, false, this);
    // Keep out of the system bars and the keyboard
    _panel.setFitsSystemWindows(true);
    setContentView(_panel);
    _panel._text.requestFocus();
    MiniEditor.set_last_mini(this, false);
    if (state == null)
      handle(getIntent());
  }

  @Override
  protected void onNewIntent(Intent i)
  {
    super.onNewIntent(i);
    setIntent(i);
    MiniEditor.dismiss_shown();
    // The small window might have changed the note
    _panel.open(_panel._store.prefs.getString("current", _panel._id));
    handle(i);
  }

  void handle(Intent i)
  {
    if (i == null)
      return;
    String action = i.getAction();
    if (Intent.ACTION_SEND.equals(action))
    {
      CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
      if (t != null)
        _panel.new_note(t.toString());
      else
      {
        Uri u = (Uri)i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (u != null)
          open(u, i.getFlags());
      }
    }
    else if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action))
    {
      if (i.getData() != null)
        open(i.getData(), i.getFlags());
    }
    String d = i.getStringExtra(EXTRA_DO);
    if (DO_OPEN.equals(d)) open_file();
    else if (DO_SAVE.equals(d)) save_file_as(_panel.file_name());
    else if (DO_MINI.equals(d)) toggle_mini();
    else if (DO_PDF.equals(d)) save_pdf_as(_panel.pdf_name());
    else if (DO_FONT.equals(d)) import_font();
  }

  void open(Uri uri, int flags)
  {
    if (!"content".equals(uri.getScheme()))
    {
      Toast.makeText(this, R.string.editor_failed, Toast.LENGTH_SHORT).show();
      return;
    }
    persist(uri, flags);
    _panel.import_file(uri, name_of(uri));
  }

  /** Keep the access to the file after the app is closed, if possible. */
  void persist(Uri uri, int flags)
  {
    flags &= Intent.FLAG_GRANT_READ_URI_PERMISSION
      | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    try { getContentResolver().takePersistableUriPermission(uri, flags); }
    catch (Exception _e) {}
  }

  String name_of(Uri uri)
  {
    try
    {
      Cursor c = getContentResolver().query(uri,
          new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null);
      try
      {
        if (c.moveToFirst() && c.getString(0) != null)
          return c.getString(0);
      }
      finally { c.close(); }
    }
    catch (Exception _e) {}
    String n = uri.getLastPathSegment();
    return n == null ? "file" : n.substring(n.lastIndexOf('/') + 1);
  }

  @Override
  protected void onActivityResult(int req, int res, Intent data)
  {
    super.onActivityResult(req, res, data);
    if (res != RESULT_OK || data == null || data.getData() == null)
      return;
    if (req == REQ_OPEN)
      open(data.getData(), data.getFlags());
    else if (req == REQ_PDF)
      _panel.save_pdf(data.getData());
    else if (req == REQ_SAVE)
    {
      persist(data.getData(), data.getFlags());
      _panel.save_to(data.getData(), name_of(data.getData()), true);
    }
  }

  @Override
  protected void onResume()
  {
    super.onResume();
    if (_asked_permission)
    {
      _asked_permission = false;
      if (MiniEditor.allowed(this))
        toggle_mini();
    }
  }

  @Override
  protected void onPause()
  {
    super.onPause();
    _panel.flush();
  }

  @Override
  public void onBackPressed()
  {
    if (!_panel.hide_sheet())
      super.onBackPressed();
  }

  // Implementation of [EditorPanel.Host]

  public void close() { finish(); }

  public void toggle_mini()
  {
    if (!MiniEditor.allowed(this))
    {
      Toast.makeText(this, R.string.editor_permission, Toast.LENGTH_LONG).show();
      _asked_permission = true;
      try
      {
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
              Uri.parse("package:" + getPackageName())));
      }
      catch (Exception _e) { _asked_permission = false; }
      return;
    }
    _panel.flush();
    finish();
    MiniEditor.show(getApplicationContext());
  }

  public void open_file()
  {
    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    // Code files often have an unknown type
    i.setType("*/*");
    start(i, REQ_OPEN);
  }

  public void save_file_as(String name)
  {
    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    // With "text/plain", ".txt" is added after other extensions
    i.setType(name.endsWith(".txt") ? "text/plain" : "application/octet-stream");
    i.putExtra(Intent.EXTRA_TITLE, name);
    start(i, REQ_SAVE);
  }

  public void save_pdf_as(String name)
  {
    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
    i.addCategory(Intent.CATEGORY_OPENABLE);
    i.setType("application/pdf");
    i.putExtra(Intent.EXTRA_TITLE, name);
    start(i, REQ_PDF);
  }

  public void share_file(Uri uri, String type)
  {
    juloo.keyboard2.art.PictureTextView.share(this, uri, type);
  }

  public void import_font()
  {
    startActivity(new Intent(this, juloo.keyboard2.art.FontImportActivity.class));
  }

  private void start(Intent i, int req)
  {
    try { startActivityForResult(i, req); }
    catch (Exception _e)
    {
      Toast.makeText(this, R.string.editor_failed, Toast.LENGTH_SHORT).show();
    }
  }

  public void share(String text) { startActivity(share_intent(text)); }

  static Intent share_intent(String text)
  {
    Intent i = new Intent(Intent.ACTION_SEND);
    i.setType("text/plain");
    i.putExtra(Intent.EXTRA_TEXT, text);
    return Intent.createChooser(i, null);
  }

  public void hide_to_edge() {}

  public void add_to_home() { MiniEditor.add_to_home(this); }
}

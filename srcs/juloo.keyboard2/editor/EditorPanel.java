package juloo.keyboard2.editor;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import juloo.keyboard2.R;
import juloo.keyboard2.art.Fonts;
import juloo.keyboard2.designer.Style;

/** The text editor, shown fullscreen by [EditorActivity] and in a small window
    by [MiniEditor]. */
final class EditorPanel extends LinearLayout
{
  interface Host
  {
    void close();
    /** Switch between fullscreen and the small window. */
    void toggle_mini();
    void open_file();
    void save_file_as(String name);
    void share(String text);
    void share_file(Uri uri, String type);
    void save_pdf_as(String name);
    void import_font();
    void add_to_home();
    /** Only for the small window. */
    void hide_to_edge();
  }

  static final int AUTOSAVE_MS = 700;

  final Style _s;
  final Host _host;
  final boolean _mini;
  final EditorStore _store;
  final Handler _handler = new Handler(Looper.getMainLooper());
  final Runnable _autosave = new Runnable() { public void run() { flush(); } };
  final CodeEditText _text;
  /** The menu and the list of notes are shown over the text. */
  final ScrollView _sheet;
  final TextView _title, _undo_btn, _redo_btn, _status;
  View _delete_armed = null;
  String _id;
  boolean _unsaved = false;

  EditorPanel(Context ctx, boolean mini, Host host)
  {
    super(ctx);
    _s = new Style(ctx);
    _host = host;
    _mini = mini;
    _store = new EditorStore(ctx);
    setOrientation(VERTICAL);
    setBackgroundColor(_s.bg);

    LinearLayout bar = new LinearLayout(ctx);
    bar.setGravity(Gravity.CENTER_VERTICAL);
    bar.setPadding(_s.dp(4), _s.dp(4), _s.dp(4), _s.dp(4));
    icon(bar, "☰", R.string.editor_notes, new Runnable() { public void run() { show_notes(); } });
    _title = _s.text("", mini ? 14 : 16, _s.text);
    _title.setSingleLine(true);
    _title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    _title.setGravity(Gravity.CENTER_VERTICAL);
    _title.setPadding(_s.dp(8), 0, _s.dp(4), 0);
    bar.addView(_title, new LayoutParams(0, _s.dp(44), 1f));
    _undo_btn = icon(bar, "↩\uFE0E", R.string.designer_undo, new Runnable() { public void run() { _text.undo(); } });
    _redo_btn = icon(bar, "↪\uFE0E", R.string.designer_redo, new Runnable() { public void run() { _text.redo(); } });
    if (!mini) // No room in the small window, it's in the menu too
      icon(bar, "Aa", R.string.editor_font, new Runnable() { public void run() { show_fonts(); } });
    icon(bar, "⋮", R.string.editor_menu, new Runnable() { public void run() { show_menu(); } });
    icon(bar, mini ? "⛶" : "❐", mini ? R.string.editor_fullscreen : R.string.editor_mini,
        new Runnable() { public void run() { _host.toggle_mini(); } });
    icon(bar, "✕", R.string.designer_close, new Runnable() { public void run() { _host.close(); } });
    addView(bar, new LayoutParams(-1, -2));

    FrameLayout body = new FrameLayout(ctx);
    _text = new CodeEditText(ctx, _s);
    _text.setHint(R.string.editor_hint);
    body.addView(_text, new FrameLayout.LayoutParams(-1, -1));
    _sheet = new ScrollView(ctx);
    _sheet.setBackgroundColor(_s.panel);
    _sheet.setVisibility(GONE);
    _sheet.setClickable(true);
    body.addView(_sheet, new FrameLayout.LayoutParams(-1, -1));
    addView(body, new LayoutParams(-1, 0, 1f));

    _status = _s.text("", 11, _s.sub);
    _status.setSingleLine(true);
    _status.setPadding(_s.dp(12), _s.dp(3), _s.dp(36), _s.dp(3));
    _status.setBackgroundColor(_s.panel);
    addView(_status, new LayoutParams(-1, -2));

    apply_options();
    String cur = _store.prefs.getString("current", null);
    open(cur != null && _store.file(cur).exists() ? cur : _store.create());
    // Next to copy and paste when some text is selected
    _text.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback() {
      public boolean onCreateActionMode(android.view.ActionMode m, android.view.Menu menu)
      {
        menu.add(0, R.string.editor_font, 50, "Aa")
          .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
      }
      public boolean onPrepareActionMode(android.view.ActionMode m, android.view.Menu menu) { return false; }
      public boolean onActionItemClicked(android.view.ActionMode m, android.view.MenuItem i)
      {
        if (i.getItemId() != R.string.editor_font)
          return false;
        int a = _text.getSelectionStart(), b = _text.getSelectionEnd();
        build_fonts(Math.min(a, b), Math.max(a, b), false);
        m.finish(); // Hides the menu, which would be over the list
        return true;
      }
      public void onDestroyActionMode(android.view.ActionMode m) {}
    });
    _text._listener = new CodeEditText.Listener() {
      public void on_edited(boolean text_changed)
      {
        if (text_changed)
        {
          _unsaved = true;
          if (_store.prefs.contains("uri_" + _id)
              && !_store.prefs.getBoolean("dirty_" + _id, false))
            _store.prefs.edit().putBoolean("dirty_" + _id, true).apply();
          _handler.removeCallbacks(_autosave);
          _handler.postDelayed(_autosave, AUTOSAVE_MS);
        }
        update();
      }
    };
  }

  private TextView icon(LinearLayout bar, String icon, int descr, final Runnable r)
  {
    TextView b = _s.button(icon, new OnClickListener() {
      public void onClick(View _v) { r.run(); }
    });
    b.setTextSize(18);
    b.setPadding(0, 0, 0, 0);
    b.setMinWidth(0);
    b.setBackground(null);
    b.setContentDescription(str(descr));
    bar.addView(b, new LayoutParams(_s.dp(_mini ? 36 : 42), _s.dp(44)));
    return b;
  }

  private String str(int id, Object... args) { return getContext().getString(id, args); }

  private void toast(int msg)
  {
    Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
  }

  /** Notes */

  void open(String id)
  {
    String text = _store.read(id);
    if (text == null)
    {
      toast(R.string.editor_failed);
      id = _store.create();
      text = "";
    }
    _id = id;
    _store.prefs.edit().putString("current", id).apply();
    _text.load(text, _store.prefs.getInt("sel_" + id, 0),
        _store.prefs.getString("fonts_" + id, null));
    apply_options(); // Notes have their own font
    _unsaved = false;
    update();
  }

  /** Save now. Must be called before leaving. */
  void flush()
  {
    _handler.removeCallbacks(_autosave);
    if (_id == null)
      return;
    _store.prefs.edit().putInt("sel_" + _id, _text.getSelectionStart()).apply();
    if (!_unsaved)
      return;
    String t = _text.getText().toString();
    // Don't keep empty notes
    if (t.length() == 0 && !_store.prefs.contains("uri_" + _id))
    {
      _store.delete(_id);
      _unsaved = false;
    }
    else if (_store.write(_id, t))
    {
      _store.prefs.edit()
        .putString("fonts_" + _id, FontSpan.save(_text.getText())).apply();
      _unsaved = false;
    }
    else
      toast(R.string.editor_failed);
  }

  /** Open a new note containing [text]. */
  void new_note(String text)
  {
    flush();
    open(_store.create());
    if (text.length() > 0)
    {
      _text.load(text, 0, null);
      _unsaved = true;
      flush();
    }
    hide_sheet();
    update();
  }

  /** Files. Reading and writing is done in the background because files might
      be on the cloud. */

  void import_file(final Uri uri, final String name)
  {
    final Context app = getContext().getApplicationContext();
    // Already opened and with changes that are not in the file yet
    for (String id : _store.list())
      if (uri.toString().equals(_store.prefs.getString("uri_" + id, null))
          && _store.prefs.getBoolean("dirty_" + id, false))
      {
        flush();
        open(id);
        hide_sheet();
        toast(R.string.editor_reopened);
        return;
      }
    new Thread() {
      public void run()
      {
        String text = null;
        int err = R.string.editor_failed;
        try
        {
          InputStream in = app.getContentResolver().openInputStream(uri);
          try
          {
            byte[] b = EditorStore.read_all(in, EditorStore.MAX_BYTES);
            if (b == null)
              err = R.string.editor_too_large;
            else if ((text = EditorStore.decode(b)) == null)
              err = R.string.editor_not_text;
          }
          finally { in.close(); }
        }
        catch (Exception _e) {}
        final String t = text;
        final int e = err;
        _handler.post(new Runnable() { public void run() {
          if (t == null) toast(e); else imported(uri, name, t);
        }});
      }
    }.start();
  }

  void imported(Uri uri, String name, String text)
  {
    boolean crlf = EditorStore.is_crlf(text);
    if (crlf)
      text = text.replace("\r\n", "\n");
    flush();
    String id = null;
    for (String i : _store.list())
      if (uri.toString().equals(_store.prefs.getString("uri_" + i, null)))
        id = i;
    if (id == null)
      id = _store.create();
    _store.prefs.edit().putString("uri_" + id, uri.toString())
      .putString("name_" + id, name).putBoolean("crlf_" + id, crlf)
      .putBoolean("dirty_" + id, false).apply();
    if (!_store.write(id, text))
      toast(R.string.editor_failed);
    open(id);
    hide_sheet();
  }

  /** Save into the file that is linked to the current note. */
  void save_to_file()
  {
    flush();
    String u = _store.prefs.getString("uri_" + _id, null);
    if (u != null)
      save_to(Uri.parse(u), _store.prefs.getString("name_" + _id, ""), false);
  }

  /** [link] is whether the note becomes linked to this file. */
  void save_to(final Uri uri, final String name, final boolean link)
  {
    final Context app = getContext().getApplicationContext();
    final String id = _id;
    final String text = _text.getText().toString();
    final boolean crlf = !link && _store.prefs.getBoolean("crlf_" + id, false);
    new Thread() {
      public void run()
      {
        boolean ok = false;
        try
        {
          // "t" removes what's left of a previous, longer content
          OutputStream out = app.getContentResolver().openOutputStream(uri, "wt");
          try
          {
            out.write((crlf ? text.replace("\n", "\r\n") : text).getBytes(EditorStore.UTF8));
          }
          finally { out.close(); }
          ok = true;
        }
        catch (Exception _e) {}
        final boolean saved = ok;
        _handler.post(new Runnable() { public void run() {
          if (!saved)
          {
            toast(R.string.editor_save_failed);
            return;
          }
          android.content.SharedPreferences.Editor e = _store.prefs.edit();
          if (link)
            e.putString("uri_" + id, uri.toString()).putString("name_" + id, name)
              .putBoolean("crlf_" + id, false);
          // Unless it was modified in the meantime
          e.putBoolean("dirty_" + id, id.equals(_id)
              && !text.equals(_text.getText().toString()));
          e.apply();
          toast(R.string.editor_saved);
          update();
        }});
      }
    }.start();
  }

  /** Display */

  void update()
  {
    _text._note_font = font_id();
    _text.update_keys_font();
    String title = _store.prefs.getString("name_" + _id, null);
    if (title != null)
      title = (_store.prefs.getBoolean("dirty_" + _id, false) ? "● " : "") + title;
    else
      title = EditorStore.title(_text.getText());
    _title.setText(title == null ? str(R.string.editor_new_note) : title);
    _undo_btn.setAlpha(_text._history.can_undo() ? 1f : .35f);
    _redo_btn.setAlpha(_text._history.can_redo() ? 1f : .35f);
    int sel = Math.max(0, _text.getSelectionEnd());
    int line = _text._lines.line_at(sel);
    int start = Math.max(0, _text.getSelectionStart());
    String st = str(R.string.editor_status, line + 1,
        sel - _text._lines.start(line) + 1, _text._lines.count());
    if (start != sel)
      st += "  ·  " + str(R.string.editor_selected, Math.abs(sel - start));
    _status.setText(st);
  }

  void apply_options()
  {
    _text.set_options(_store.prefs.getBoolean("wrap", true),
        _store.prefs.getBoolean("numbers", true),
        typeface(),
        _store.prefs.getInt("size", 15));
  }

  /** Font of the whole note, empty for the default. */
  String font_id()
  {
    // "font" is from the version where all the notes had the same font
    return _store.prefs.getString("font_" + _id, _store.prefs.getString("font", ""));
  }

  private android.graphics.Typeface typeface()
  {
    android.graphics.Typeface t = Fonts.get(getContext(), font_id());
    if (t != null)
      return t;
    return _store.prefs.getBoolean("mono", true)
      ? android.graphics.Typeface.MONOSPACE : android.graphics.Typeface.DEFAULT;
  }

  /** Choose the font of the selected text, or of what will be typed next if
      there's no selection. */
  void show_fonts()
  {
    if (_sheet.getVisibility() == VISIBLE && "fonts".equals(_sheet.getTag()))
    {
      hide_sheet();
      return;
    }
    int a = Math.max(0, _text.getSelectionStart());
    int b = Math.max(0, _text.getSelectionEnd());
    build_fonts(Math.min(a, b), Math.max(a, b), false);
  }

  /** [whole] to change the font of the whole note. */
  void build_fonts(int start, int end, final boolean whole)
  {
    LinearLayout l = open_sheet();
    _sheet.setTag("fonts");
    _sheet.scrollTo(0, 0);
    TextView t = _s.text(str(whole ? R.string.editor_font_note
          : start < end ? R.string.editor_font_selection
          : R.string.editor_font_next), 13, _s.sub);
    t.setPadding(_s.dp(8), _s.dp(8), _s.dp(8), _s.dp(4));
    l.addView(t);
    if (!whole)
      item(l, str(R.string.editor_font_whole), new Runnable() {
        public void run() { build_fonts(0, 0, true); }
      }).setTextColor(_s.accent);
    String cur = whole ? null : start < end
      ? FontSpan.typing(_text.getText(), start, end) : _text.typing_font();
    if (cur == null)
      cur = font_id();
    font_item(l, "", str(R.string.editor_font_default), null, cur, start, end, whole);
    for (Fonts.Font f : Fonts.list(getContext()))
      font_item(l, f.id, juloo.keyboard2.art.PictureTextView.label(getContext(), f),
          f.sample == null ? Fonts.get(getContext(), f.id) : null, cur, start, end, whole);
    item(l, "＋  " + str(R.string.picture_add_font), new Runnable() {
      public void run() { hide_sheet(); _host.import_font(); }
    }).setTextColor(_s.accent);
  }

  private void font_item(LinearLayout l, final String id, CharSequence name,
      android.graphics.Typeface font, String cur, final int start, final int end,
      final boolean whole)
  {
    TextView t = item(l, "", new Runnable() { public void run() {
      if (whole || start < end)
        set_font(id, start, end);
      else
        set_next_font(id);
      hide_sheet();
    }});
    t.setText(name);
    t.setTypeface(font);
    if (id.equals(cur))
      t.setTextColor(_s.accent);
  }

  void set_next_font(String id)
  {
    _text.set_next_font(id.equals(font_id()) ? null : id);
    update();
  }

  /** Font of a part of the text, or of the whole note if [start == end]. */
  void set_font(String id, int start, int end)
  {
    Editable text = _text.getText();
    end = Math.min(end, text.length());
    if (start < end)
      FontSpan.apply(getContext(), text, start, end, id.equals(font_id()) ? null : id);
    else
    {
      _store.prefs.edit().putString("font_" + _id, id).remove("font").apply();
      FontSpan.apply(getContext(), text, 0, text.length(), null);
      apply_options();
    }
    update();
    // The text didn't change but the fonts must be saved
    _unsaved = true;
    _handler.removeCallbacks(_autosave);
    _handler.postDelayed(_autosave, AUTOSAVE_MS);
  }

  /** PDF, the only way to keep the fonts out of this app. */

  NotePdf pdf()
  {
    return new NotePdf(new android.text.SpannedString(_text.getText()), typeface(),
        _store.prefs.getInt("size", 15) * 0.9f);
  }

  String pdf_name() { return file_name().replaceAll("\\.[^.]{1,5}$", "") + ".pdf"; }

  void save_pdf(final Uri uri)
  {
    final Context app = getContext().getApplicationContext();
    final NotePdf p = pdf();
    new Thread() {
      public void run()
      {
        boolean ok = false;
        try
        {
          OutputStream out = app.getContentResolver().openOutputStream(uri, "w");
          try { p.write(out); }
          finally { out.close(); }
          ok = true;
        }
        catch (Exception _e) {}
        final int msg = ok ? R.string.editor_saved : R.string.editor_failed;
        _handler.post(new Runnable() { public void run() { toast(msg); }});
      }
    }.start();
  }

  void share_pdf()
  {
    try
    {
      java.io.File d = new java.io.File(getContext().getCacheDir(), "pictures/pdf");
      d.mkdirs();
      java.io.File[] old = d.listFiles();
      if (old != null)
        for (java.io.File f : old)
          if (f.lastModified() < System.currentTimeMillis() - 86400000)
            f.delete();
      java.io.File f = new java.io.File(d, pdf_name());
      OutputStream out = new java.io.FileOutputStream(f);
      try { pdf().write(out); }
      finally { out.close(); }
      _host.share_file(androidx.core.content.FileProvider.getUriForFile(getContext(),
            getContext().getPackageName() + ".pictures", f), "application/pdf");
    }
    catch (Exception _e) { toast(R.string.editor_failed); }
  }

  boolean hide_sheet()
  {
    boolean was = _sheet.getVisibility() == VISIBLE;
    _sheet.setVisibility(GONE);
    _text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    return was;
  }

  private LinearLayout open_sheet()
  {
    _delete_armed = null;
    LinearLayout l = new LinearLayout(getContext());
    l.setOrientation(VERTICAL);
    l.setPadding(_s.dp(8), _s.dp(4), _s.dp(8), _s.dp(16));
    _sheet.removeAllViews();
    _sheet.addView(l, new ViewGroup.LayoutParams(-1, -2));
    _sheet.scrollTo(0, 0);
    _sheet.setVisibility(VISIBLE);
    _text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    return l;
  }

  private TextView item(LinearLayout l, String label, final Runnable r)
  {
    TextView b = _s.button(label, new OnClickListener() {
      public void onClick(View _v) { r.run(); }
    });
    b.setTextSize(15);
    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    b.setMinHeight(_s.dp(46));
    LayoutParams p = new LayoutParams(-1, -2);
    p.setMargins(0, _s.dp(5), 0, 0);
    l.addView(b, p);
    return b;
  }

  void show_notes()
  {
    if (_sheet.getVisibility() == VISIBLE && "notes".equals(_sheet.getTag()))
    {
      hide_sheet();
      return;
    }
    flush();
    LinearLayout l = open_sheet();
    _sheet.setTag("notes");
    item(l, "+  " + str(R.string.editor_new_note), new Runnable() {
      public void run() { new_note(""); }
    }).setTextColor(_s.accent);
    item(l, str(R.string.editor_open_file), new Runnable() {
      public void run() { hide_sheet(); _host.open_file(); }
    });
    for (final String id : _store.list())
    {
      String name = _store.prefs.getString("name_" + id, null);
      if (name == null)
      {
        String t = _store.read(id);
        name = (t == null) ? null : EditorStore.title(t);
      }
      else
        name = "🗎 " + name;
      if (name == null)
        name = str(R.string.editor_new_note);
      TextView b = item(l, "", new Runnable() {
        public void run() { flush(); open(id); hide_sheet(); }
      });
      android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(name);
      int at = sb.length();
      sb.append("\n").append(DateUtils.getRelativeTimeSpanString(_store.file(id).lastModified()));
      sb.setSpan(new android.text.style.RelativeSizeSpan(.75f), at, sb.length(), 0);
      sb.setSpan(new android.text.style.ForegroundColorSpan(_s.sub), at, sb.length(), 0);
      b.setText(sb);
      if (id.equals(_id))
        b.setTextColor(_s.accent);
    }
  }

  private void option(LinearLayout l, int label, final String key)
  {
    boolean on = _store.prefs.getBoolean(key, true);
    item(l, (on ? "☑  " : "☐  ") + str(label), new Runnable() {
      public void run()
      {
        _store.prefs.edit().putBoolean(key, !_store.prefs.getBoolean(key, true)).apply();
        apply_options();
        build_menu();
      }
    });
  }

  void show_menu()
  {
    if (_sheet.getVisibility() == VISIBLE && "menu".equals(_sheet.getTag()))
      hide_sheet();
    else
      build_menu();
  }

  void build_menu()
  {
    int y = _sheet.getVisibility() == VISIBLE ? _sheet.getScrollY() : 0;
    LinearLayout l = open_sheet();
    _sheet.setTag("menu");
    if (_store.prefs.contains("uri_" + _id))
      item(l, str(R.string.editor_save_to, _store.prefs.getString("name_" + _id, "")),
          new Runnable() { public void run() { hide_sheet(); save_to_file(); } })
        .setTextColor(_s.accent);
    if (_mini)
      item(l, str(R.string.editor_hide), new Runnable() {
        public void run() { hide_sheet(); _host.hide_to_edge(); }
      });
    option(l, R.string.editor_wrap, "wrap");
    option(l, R.string.editor_numbers, "numbers");
    option(l, R.string.editor_mono, "mono");
    item(l, str(R.string.editor_font), new Runnable() {
      public void run() { show_fonts(); }
    });
    LinearLayout r = new LinearLayout(getContext());
    r.setGravity(Gravity.CENTER_VERTICAL);
    r.setBackground(_s.box(_s.key_action, 10));
    size_button(r, "−", -1);
    TextView v = _s.text(str(R.string.editor_size, _store.prefs.getInt("size", 15)), 15, _s.text);
    v.setGravity(Gravity.CENTER);
    r.addView(v, new LayoutParams(0, -2, 1f));
    size_button(r, "+", 1);
    LayoutParams p = new LayoutParams(-1, -2);
    p.setMargins(0, _s.dp(5), 0, 0);
    l.addView(r, p);
    item(l, str(R.string.editor_save_as), new Runnable() {
      public void run() { hide_sheet(); flush(); _host.save_file_as(file_name()); }
    });
    item(l, str(R.string.editor_save_pdf), new Runnable() {
      public void run() { hide_sheet(); flush(); _host.save_pdf_as(pdf_name()); }
    });
    item(l, str(R.string.editor_share_pdf), new Runnable() {
      public void run() { hide_sheet(); flush(); share_pdf(); }
    });
    item(l, str(R.string.editor_share), new Runnable() {
      public void run() { hide_sheet(); flush(); _host.share(_text.getText().toString()); }
    });
    if (android.os.Build.VERSION.SDK_INT >= 26)
      item(l, str(R.string.editor_add_home), new Runnable() {
        public void run() { hide_sheet(); _host.add_to_home(); }
      });
    TextView[] del = new TextView[1];
    del[0] = item(l, str(R.string.editor_delete), new Runnable() {
      public void run()
      {
        if (_delete_armed == null) // Ask first
        {
          _delete_armed = del[0];
          del[0].setText(R.string.editor_delete_confirm);
          return;
        }
        delete_note();
      }
    });
    del[0].setTextColor(_s.danger);
    final int fy = y;
    _sheet.post(new Runnable() { public void run() { _sheet.scrollTo(0, fy); } });
  }

  private void size_button(LinearLayout r, String label, final int d)
  {
    TextView b = _s.button(label, new OnClickListener() {
      public void onClick(View _v)
      {
        int s = _store.prefs.getInt("size", 15) + d;
        _store.prefs.edit().putInt("size", Math.max(9, Math.min(32, s))).apply();
        apply_options();
        build_menu();
      }
    });
    b.setContentDescription(str(R.string.editor_size, d) );
    r.addView(b);
  }

  /** Delete the current note. The file it's linked to isn't deleted. */
  void delete_note()
  {
    _handler.removeCallbacks(_autosave);
    _unsaved = false;
    _store.delete(_id);
    java.util.List<String> l = _store.list();
    open(l.isEmpty() ? _store.create() : l.get(0));
    hide_sheet();
  }

  /** Suggested name when saving as a file. */
  String file_name()
  {
    String n = _store.prefs.getString("name_" + _id, null);
    if (n != null)
      return n;
    n = EditorStore.title(_text.getText());
    if (n == null)
      return "note.txt";
    n = n.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").trim();
    if (n.length() > 40)
      n = n.substring(0, 40).trim();
    return (n.length() == 0 ? "note" : n) + ".txt";
  }
}

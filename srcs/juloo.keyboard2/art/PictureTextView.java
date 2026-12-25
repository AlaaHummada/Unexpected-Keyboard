package juloo.keyboard2.art;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import juloo.keyboard2.KeyValue;
import juloo.keyboard2.R;

/** Panel above the keyboard to write in any font and send it as a picture.
    While it's open, typing goes into the picture. */
public final class PictureTextView extends LinearLayout
{
  public interface Callback
  {
    void insert_text(String text);
    void send_picture(Bitmap b);
    /** Font of the letters on the keyboard, [null] for the usual one. */
    void set_keys_font(Typeface font);
    void import_font();
  }

  static final String PREFS = "picture_text";

  Callback _callback = null;
  final int _label, _key;
  final float _density;
  final ImageView _preview;
  final TextView _hint;
  final LinearLayout _fonts;
  /** Kept when the panel is closed, until it's sent. */
  final StringBuilder _text = new StringBuilder();
  String _font = "";
  int _style = 0;
  Bitmap _bitmap = null;
  /** Font about to be deleted. */
  String _deleting = null;

  public PictureTextView(Context ctx, AttributeSet attrs)
  {
    super(ctx, attrs);
    TypedArray a = ctx.obtainStyledAttributes(new int[]{ R.attr.colorLabel });
    _label = a.getColor(0, 0xFFFFFFFF);
    a.recycle();
    a = ctx.obtainStyledAttributes(new int[]{ R.attr.colorKeyAction });
    _key = a.getColor(0, 0xFF444444);
    a.recycle();
    _density = getResources().getDisplayMetrics().density;
    setOrientation(VERTICAL);

    android.widget.FrameLayout box = new android.widget.FrameLayout(ctx);
    _preview = new ImageView(ctx);
    _preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
    box.addView(_preview, new android.widget.FrameLayout.LayoutParams(-1, -1));
    _hint = text(15, _label);
    _hint.setText(R.string.picture_hint);
    _hint.setGravity(Gravity.CENTER);
    _hint.setPadding(dp(24), 0, dp(24), 0);
    _hint.setAlpha(0.8f);
    box.addView(_hint, new android.widget.FrameLayout.LayoutParams(-1, -1));
    LayoutParams bp = new LayoutParams(-1, dp(130));
    bp.setMargins(dp(8), dp(6), dp(8), dp(4));
    addView(box, bp);

    HorizontalScrollView scroll = new HorizontalScrollView(ctx);
    scroll.setHorizontalScrollBarEnabled(false);
    _fonts = new LinearLayout(ctx);
    _fonts.setPadding(dp(6), 0, dp(6), dp(4));
    _fonts.setBaselineAligned(false);
    scroll.addView(_fonts);
    addView(scroll);

    LinearLayout bar = new LinearLayout(ctx);
    bar.setBaselineAligned(false);
    bar.setPadding(dp(6), 0, dp(6), dp(4));
    button(bar, "✕", R.string.picture_close, 0, new Runnable() { public void run() { close(); } });
    button(bar, "🎨", R.string.picture_style, 0, new Runnable() { public void run() {
      _style = (_style + 1) % TextPicture.STYLES.length;
      save();
      refresh();
    }});
    button(bar, ctx.getString(R.string.picture_as_text), 0, 1f, new Runnable() { public void run() {
      if (_text.length() == 0) return;
      _callback.insert_text(_text.toString());
      clear();
    }});
    TextView send = button(bar, ctx.getString(R.string.picture_send), 0, 1.3f, new Runnable() { public void run() { send(); } });
    send.setTextColor(_key | 0xFF000000);
    send.setBackground(round(_label));
    addView(bar);
  }

  int dp(float v) { return Math.round(v * _density); }

  GradientDrawable round(int color)
  {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(14));
    d.setColor(color);
    return d;
  }

  TextView text(int size, int color)
  {
    TextView t = new TextView(getContext());
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
    return t;
  }

  TextView button(LinearLayout l, String label, int descr, float weight, final Runnable r)
  {
    TextView t = text(15, _label);
    t.setText(label);
    t.setGravity(Gravity.CENTER);
    t.setSingleLine(true);
    t.setBackground(round(_key));
    if (descr != 0)
      t.setContentDescription(getContext().getString(descr));
    t.setOnClickListener(new OnClickListener() { public void onClick(View _v) { r.run(); } });
    LayoutParams p = new LayoutParams(weight > 0 ? 0 : dp(48), dp(40), weight);
    p.setMargins(dp(3), 0, dp(3), 0);
    l.addView(t, p);
    return t;
  }

  /** Opening and closing */

  public boolean is_open() { return getVisibility() == VISIBLE; }

  SharedPreferences prefs()
  {
    try { return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    catch (Exception _e) { return null; } // The phone is locked
  }

  void save()
  {
    SharedPreferences p = prefs();
    if (p != null)
      p.edit().putString("font", _font).putInt("style", _style).apply();
  }

  public void open(Callback cb)
  {
    _callback = cb;
    SharedPreferences p = prefs();
    if (p != null)
    {
      _font = p.getString("font", "");
      _style = p.getInt("style", 0);
    }
    if (Fonts.get(getContext(), _font) == null)
      _font = Fonts.BUNDLED[0][0];
    boolean small = getResources().getConfiguration().screenHeightDp < 480;
    ((View)_preview.getParent()).getLayoutParams().height = dp(small ? 60 : 130);
    setVisibility(VISIBLE);
    refresh_fonts();
    refresh();
    _callback.set_keys_font(typeface());
  }

  public void close()
  {
    if (!is_open())
      return;
    setVisibility(GONE);
    _preview.setImageBitmap(null);
    _bitmap = null;
    if (_callback != null)
      _callback.set_keys_font(null);
  }

  Typeface typeface() { return Fonts.get(getContext(), _font); }

  void clear()
  {
    _text.setLength(0);
    refresh();
  }

  void send()
  {
    if (_bitmap == null)
      return;
    _callback.send_picture(_bitmap);
    clear();
  }

  /** Typing. Returns [false] if the key must do what it usually does. */
  public boolean handle_key(KeyValue k)
  {
    if (!is_open())
      return false;
    switch (k.getKind())
    {
      case Char: return type(String.valueOf(k.getChar()));
      case String: return type(k.getString());
      case Editing:
        switch (k.getEditing())
        {
          case SPACE_BAR: return type(" ");
          case BACKSPACE:
            if (_text.length() > 0)
              _text.setLength(_text.offsetByCodePoints(_text.length(), -1));
            refresh();
            return true;
          case FIND: close(); return false;
          default: return false;
        }
      case Keyevent:
        switch (k.getKeyevent())
        {
          case KeyEvent.KEYCODE_ENTER: return type("\n");
          case KeyEvent.KEYCODE_ESCAPE: close(); return true;
          default: return false;
        }
      case Event:
        return k.getEvent() == KeyValue.Event.ACTION && type("\n");
      default: return false;
    }
  }

  boolean type(String s)
  {
    if (_text.length() < 1500)
      _text.append(s);
    refresh();
    return true;
  }

  /** Display */

  void refresh()
  {
    boolean empty = TextUtils.getTrimmedLength(_text) == 0;
    _bitmap = empty ? null
      : TextPicture.draw(_text.toString().trim(), typeface(), _style);
    _preview.setImageBitmap(_bitmap);
    _hint.setVisibility(empty ? VISIBLE : GONE);
  }

  void refresh_fonts()
  {
    _fonts.removeAllViews();
    chip("＋", null, new Runnable() { public void run() { _callback.import_font(); } })
      .setContentDescription(getContext().getString(R.string.picture_add_font));
    for (final Fonts.Font f : Fonts.list(getContext()))
    {
      final boolean deleting = f.id.equals(_deleting);
      TextView t = chip(deleting ? getContext().getString(R.string.picture_delete_font) : label(getContext(), f),
          deleting || f.sample != null ? null : Fonts.get(getContext(), f.id), new Runnable() { public void run() {
            if (deleting)
            {
              Fonts.delete(getContext(), f.id);
              if (f.id.equals(_font))
                _font = Fonts.BUNDLED[0][0];
            }
            else
              _font = f.id;
            _deleting = null;
            save();
            refresh_fonts();
            refresh();
            _callback.set_keys_font(typeface());
          }});
      if (f.id.equals(_font))
      {
        t.setBackground(round(_label));
        t.setTextColor(_key | 0xFF000000);
      }
      if (f.imported)
        t.setOnLongClickListener(new OnLongClickListener() { public boolean onLongClick(View _v) {
          _deleting = f.id;
          refresh_fonts();
          return true;
        }});
    }
  }

  /** Name of a font, with a sample if it can't be read in this font. */
  public static CharSequence label(Context ctx, Fonts.Font f)
  {
    final Typeface t = Fonts.get(ctx, f.id);
    if (f.sample == null || t == null)
      return f.name;
    android.text.SpannableString s = new android.text.SpannableString(f.name + "  " + f.sample);
    s.setSpan(new android.text.style.MetricAffectingSpan() {
      @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(t); }
      @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(t); }
    }, f.name.length() + 2, s.length(), 0);
    return s;
  }

  TextView chip(CharSequence label, Typeface font, final Runnable r)
  {
    TextView t = text(15, _label);
    t.setText(label);
    if (font != null)
      t.setTypeface(font);
    t.setSingleLine(true);
    t.setIncludeFontPadding(false);
    t.setGravity(Gravity.CENTER);
    t.setPadding(dp(12), 0, dp(12), 0);
    t.setBackground(round(_key));
    t.setOnClickListener(new OnClickListener() { public void onClick(View _v) { r.run(); } });
    LayoutParams p = new LayoutParams(-2, dp(40));
    p.setMargins(dp(3), 0, dp(3), 0);
    _fonts.addView(t, p);
    return t;
  }

  /** Send a file with the app that the user chooses. */
  public static void share(Context ctx, android.net.Uri uri, String type)
  {
    Intent i = new Intent(Intent.ACTION_SEND);
    i.setType(type);
    i.putExtra(Intent.EXTRA_STREAM, uri);
    i.setClipData(android.content.ClipData.newRawUri(null, uri));
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    Intent c = Intent.createChooser(i, null);
    c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
    ctx.startActivity(c);
  }

  public static android.net.Uri save(Context ctx, Bitmap b) throws Exception
  {
    return TextPicture.save(ctx, b);
  }
}

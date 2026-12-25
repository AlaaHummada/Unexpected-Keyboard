package juloo.keyboard2.designer;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import juloo.keyboard2.KeyValue;
import juloo.keyboard2.Theme;

/** Colors and drawing helpers shared by the layout designer and the text editor. */
public final class Style
{
  public final Context ctx;
  public final float density;
  public final int bg, panel, key, key_action, key_ghost, text, sub, accent, on_accent, danger;
  private final Paint _fill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _label = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint _icon = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint.FontMetrics _fm = new Paint.FontMetrics();

  public Style(Context c)
  {
    ctx = c;
    density = c.getResources().getDisplayMetrics().density;
    boolean night = (c.getResources().getConfiguration().uiMode
        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    bg = night ? 0xFF16181C : 0xFFE9EBEF;
    panel = night ? 0xFF20242A : 0xFFFFFFFF;
    key = night ? 0xFF343A43 : 0xFFFFFFFF;
    key_action = night ? 0xFF262B32 : 0xFFD3D8E0;
    key_ghost = night ? 0xFF1F2328 : 0xFFDFE2E7;
    text = night ? 0xFFF1F3F5 : 0xFF16181C;
    sub = night ? 0xFFA9B1BC : 0xFF59626E;
    accent = night ? 0xFF6FB1FF : 0xFF1666C5;
    on_accent = night ? 0xFF0B1B2E : 0xFFFFFFFF;
    danger = night ? 0xFFFF8A80 : 0xFFB3261E;
    _stroke.setStyle(Paint.Style.STROKE);
    _label.setTextAlign(Paint.Align.CENTER);
    _icon.setTextAlign(Paint.Align.CENTER);
    _icon.setTypeface(Theme.getKeyFont(c));
  }

  public int dp(float v) { return Math.round(v * density); }

  void fill(Canvas c, RectF r, float radius, int color)
  {
    _fill.setColor(color);
    c.drawRoundRect(r, radius, radius, _fill);
  }

  void outline(Canvas c, RectF r, float radius, int color, float width)
  {
    _stroke.setColor(color);
    _stroke.setStrokeWidth(width);
    c.drawRoundRect(r, radius, radius, _stroke);
  }

  /** Draw a key's symbol centered on a point, shrunk to fit [max_w]. */
  void symbol(Canvas c, KeyValue kv, float cx, float cy, float size, float max_w, int color)
  {
    boolean icon = kv.hasFlagsAny(KeyValue.FLAG_KEY_FONT);
    draw(c, visible(kv.getString()), icon ? _icon : _label, cx, cy,
        icon ? size * 1.15f : size, max_w, color);
  }

  void string(Canvas c, String s, float cx, float cy, float size, float max_w, int color)
  {
    draw(c, s, _label, cx, cy, size, max_w, color);
  }

  private void draw(Canvas c, String s, Paint p, float cx, float cy, float size, float max_w, int color)
  {
    p.setColor(color);
    p.setTextSize(size);
    float w = p.measureText(s);
    if (w > max_w && w > 0)
    {
      float fit = Math.max(size * max_w / w, size * 0.45f);
      p.setTextSize(fit);
      // Still too long: cut it
      if (fit * w > size * max_w * 1.02f && s.length() > 1)
      {
        int n = p.breakText(s, true, Math.max(1, max_w - p.measureText("…")), null);
        s = s.substring(0, n) + "…";
      }
    }
    p.getFontMetrics(_fm);
    c.drawText(s, cx, cy - (_fm.ascent + _fm.descent) / 2, p);
  }

  /** Spaces and lone combining marks aren't visible on their own. */
  static String visible(String s)
  {
    if (s.equals("")) // The "removed" key
      return "∅";
    if (s.equals(" "))
      return "␣";
    if (s.equals("\n"))
      return "⏎";
    if (s.length() == 1
        && Character.getType(s.charAt(0)) == Character.NON_SPACING_MARK)
      return "\u25CC" + s;
    return s;
  }

  public GradientDrawable box(int color, float radius_dp)
  {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(radius_dp * density);
    return d;
  }

  /** A flat button. */
  public TextView button(String label, View.OnClickListener l)
  {
    TextView b = new TextView(ctx);
    b.setText(label);
    b.setTextColor(text);
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
    b.setGravity(Gravity.CENTER);
    b.setMinHeight(dp(44));
    b.setMinWidth(dp(44));
    b.setPadding(dp(12), dp(6), dp(12), dp(6));
    b.setBackground(new android.graphics.drawable.RippleDrawable(
          android.content.res.ColorStateList.valueOf((accent & 0xFFFFFF) | 0x40000000),
          box(key_action, 10), null));
    b.setClickable(true);
    b.setFocusable(true);
    b.setOnClickListener(l);
    return b;
  }

  public TextView text(String s, float sp, int color)
  {
    TextView t = new TextView(ctx);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    return t;
  }
}

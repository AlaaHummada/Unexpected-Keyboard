package juloo.keyboard2.editor;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import juloo.keyboard2.art.Fonts;
import org.json.JSONArray;
import org.json.JSONException;

/** Part of a note written in an other font. */
final class FontSpan extends MetricAffectingSpan
{
  /** See [Fonts], empty for the default font. */
  final String id;
  final Typeface _font;

  FontSpan(Context ctx, String id_)
  {
    id = id_;
    Typeface t = Fonts.get(ctx, id_);
    _font = (t == null) ? Typeface.DEFAULT : t;
  }

  @Override public void updateMeasureState(TextPaint p) { p.setTypeface(_font); }
  @Override public void updateDrawState(TextPaint p) { p.setTypeface(_font); }

  /** Change the font of a part of the text. [null] to use the note's font. */
  static void apply(Context ctx, Editable s, int start, int end, String id)
  {
    for (FontSpan f : s.getSpans(start, end, FontSpan.class))
    {
      int a = s.getSpanStart(f), b = s.getSpanEnd(f);
      if (b <= start || a >= end)
        continue; // Only touching
      s.removeSpan(f);
      if (a < start)
        set(s, new FontSpan(ctx, f.id), a, start);
      if (b > end)
        set(s, new FontSpan(ctx, f.id), end, b);
    }
    if (id != null && start < end)
      set(s, new FontSpan(ctx, id), start, end);
  }

  /** What's typed at the end is in the same font. */
  private static void set(Editable s, FontSpan f, int a, int b)
  {
    s.setSpan(f, a, b, Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
  }

  /** [null] if there's nothing to save. */
  static String save(Spanned s)
  {
    JSONArray r = new JSONArray();
    for (FontSpan f : s.getSpans(0, s.length(), FontSpan.class))
      if (s.getSpanStart(f) < s.getSpanEnd(f))
        r.put(s.getSpanStart(f)).put(s.getSpanEnd(f)).put(f.id);
    return r.length() == 0 ? null : r.toString();
  }

  static void load(Context ctx, Editable s, String saved)
  {
    if (saved == null)
      return;
    try
    {
      JSONArray r = new JSONArray(saved);
      for (int i = 0; i + 2 < r.length(); i += 3)
      {
        int a = Math.max(0, r.getInt(i)), b = Math.min(s.length(), r.getInt(i + 1));
        if (a < b)
          set(s, new FontSpan(ctx, r.getString(i + 2)), a, b);
      }
    }
    catch (JSONException _e) {}
  }
}

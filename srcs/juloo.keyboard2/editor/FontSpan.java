package juloo.keyboard2.editor;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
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
    // [getSpans] doesn't return the ones that are only touching
    for (FontSpan f : s.getSpans(Math.max(0, start - 1),
          Math.min(s.length(), end + 1), FontSpan.class))
    {
      int a = s.getSpanStart(f), b = s.getSpanEnd(f);
      if (f.id.equals(id) && b >= start && a <= end) // Make a single part, also when only touching
      {
        s.removeSpan(f);
        start = Math.min(start, a);
        end = Math.max(end, b);
        continue;
      }
      if (b <= start || a >= end)
      {
        if (a == b) // The text was deleted
          s.removeSpan(f);
        continue; // Only touching
      }
      s.removeSpan(f);
      if (a < start)
        set(s, new FontSpan(ctx, f.id), a, start);
      if (b > end)
        set(s, new FontSpan(ctx, f.id), end, b);
    }
    if (id != null && start < end)
      set(s, new FontSpan(ctx, id), start, end);
  }

  /** Font of what would be typed over [start, end]. [null] for the note's
      font. */
  static String typing(Spanned s, int start, int end)
  {
    String id = null;
    for (FontSpan f : s.getSpans(start, end, FontSpan.class))
    {
      int a = s.getSpanStart(f), b = s.getSpanEnd(f);
      if (start == end && a == b && a == start)
        return f.id; // The text was just deleted, it might be a correction
      if (start < end ? (a <= start && b > start) : (a < start && b >= start))
        id = f.id;
    }
    return id;
  }

  /** Whether [start, end] is entirely in this font and no other. */
  static boolean is(Spanned s, int start, int end, String id)
  {
    int n = 0;
    for (FontSpan f : s.getSpans(start, end, FontSpan.class))
    {
      int a = s.getSpanStart(f), b = s.getSpanEnd(f);
      if (a >= end || b <= start)
        continue;
      if (!f.id.equals(id) || a > start || b < end)
        return false;
      n++;
    }
    return n == (id == null ? 0 : 1);
  }

  /** What's typed at the end is in the same font. */
  private static void set(Editable s, FontSpan f, int a, int b)
  {
    s.setSpan(f, a, b, Spanned.SPAN_EXCLUSIVE_INCLUSIVE);
  }

  /** Fonts between [start] and [end], relative to [start] and in order.
      [null] if there's none. */
  static List<EditHistory.Font> list(Spanned s, int start, int end)
  {
    List<EditHistory.Font> r = null;
    for (FontSpan f : s.getSpans(start, end, FontSpan.class))
    {
      int a = Math.max(start, s.getSpanStart(f)), b = Math.min(end, s.getSpanEnd(f));
      if (a >= b)
        continue;
      if (r == null)
        r = new ArrayList<EditHistory.Font>();
      r.add(new EditHistory.Font(a - start, b - start, f.id));
    }
    if (r != null)
      Collections.sort(r, new Comparator<EditHistory.Font>() {
        public int compare(EditHistory.Font a, EditHistory.Font b) { return a.start - b.start; }
      });
    // A part might be cut in two after undoing
    for (int i = (r == null) ? 0 : r.size() - 1; i > 0; i--)
    {
      EditHistory.Font a = r.get(i - 1), b = r.get(i);
      if (a.end != b.start || !a.id.equals(b.id))
        continue;
      r.set(i - 1, new EditHistory.Font(a.start, b.end, a.id));
      r.remove(i);
    }
    return r;
  }

  /** [null] if there's nothing to save. */
  static String save(Spanned s)
  {
    List<EditHistory.Font> l = list(s, 0, s.length());
    if (l == null)
      return null;
    JSONArray r = new JSONArray();
    for (EditHistory.Font f : l)
      r.put(f.start).put(f.end).put(f.id);
    return r.toString();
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

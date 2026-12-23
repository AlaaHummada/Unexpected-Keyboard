package juloo.keyboard2;

import java.util.ArrayList;
import java.util.List;

/** Text search used by the find bar. Pure functions, independent from
    Android. Matching ignores case, Arabic harakat and other combining marks,
    and the different forms of alef (أ إ آ ٱ match ا), so that typing a
    word plainly finds it however it is written. */
public final class TextFind
{
  /** Find every match of [query] in [text]. Each match is {start, end} in
      [text], end excluded; matches don't overlap. Marks written on the last
      letter of a match are included in it. */
  public static List<int[]> find_all(CharSequence text, String query)
  {
    List<int[]> res = new ArrayList<int[]>();
    StringBuilder q = new StringBuilder();
    for (int i = 0; i < query.length(); i++)
    {
      char c = query.charAt(i);
      if (!is_mark(c))
        q.append(fold(c));
    }
    if (q.length() == 0)
      return res;
    // Folded text, without marks, and the index in [text] of each of its
    // characters.
    int n = text.length();
    StringBuilder t = new StringBuilder(n);
    int[] map = new int[n];
    for (int i = 0; i < n; i++)
    {
      char c = text.charAt(i);
      if (is_mark(c))
        continue;
      map[t.length()] = i;
      t.append(fold(c));
    }
    String ts = t.toString();
    String qs = q.toString();
    int from = 0;
    while (true)
    {
      int k = ts.indexOf(qs, from);
      if (k < 0)
        break;
      int start = map[k];
      int end = map[k + qs.length() - 1] + 1;
      while (end < n && is_mark(text.charAt(end)))
        end++;
      res.add(new int[]{ start, end });
      from = k + qs.length();
    }
    return res;
  }

  /** Index of the first match starting at or after [pos], wrapping around
      to the first match. -1 if there are no matches. */
  public static int first_from(List<int[]> matches, int pos)
  {
    if (matches.isEmpty())
      return -1;
    for (int i = 0; i < matches.size(); i++)
      if (matches.get(i)[0] >= pos)
        return i;
    return 0;
  }

  static boolean is_mark(char c)
  {
    int t = Character.getType(c);
    return t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK
      || c == '\u0640'; // Tatweel
  }

  static char fold(char c)
  {
    switch (c)
    {
      case '\u0623': case '\u0625': case '\u0622': case '\u0671':
        return '\u0627'; // Alef forms
      case '\u0130': return 'i'; // İ
    }
    return Character.toLowerCase(c);
  }
}

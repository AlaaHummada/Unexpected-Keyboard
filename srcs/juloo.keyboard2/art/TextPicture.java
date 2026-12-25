package juloo.keyboard2.art;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;

/** Draws text as a picture. */
final class TextPicture
{
  /** {background, text} */
  static final int[][] STYLES = new int[][]{
    {0xFFFBF6E9, 0xFF1B1B1B}, // Ink on paper
    {0xFF14161A, 0xFFFFFFFF}, // Night
    {0xFF0F3D2E, 0xFFE8C766}, // Gold on green
    {0xFF17120B, 0xFFE2B857}, // Gold on black
    {0xFF0B3954, 0xFFF5F1E3}, // Blue
    {0xFF7A1F1F, 0xFFF7E7CE}, // Red
  };
  static final int MAX_WIDTH = 1080;
  static final int MAX_HEIGHT = 2400;

  static Bitmap draw(String text, Typeface font, int style)
  {
    int[] colors = STYLES[Math.abs(style) % STYLES.length];
    TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    p.setTypeface(font == null ? Typeface.DEFAULT : font);
    p.setColor(colors[1]);
    float size = text.length() < 25 ? 150 : text.length() < 70 ? 110 : 76;
    StaticLayout l;
    int pad;
    while (true)
    {
      p.setTextSize(size);
      // Letters of some styles go far out of their line
      pad = (int)(size * 0.55f);
      l = new StaticLayout(text, p, MAX_WIDTH - 2 * pad,
          Layout.Alignment.ALIGN_CENTER, 1f, 0f, true);
      if (size <= 24 || (l.getHeight() + 2 * pad <= MAX_HEIGHT && !cuts_word(text, l)))
        break;
      size *= 0.85f;
    }
    float w = 0;
    for (int i = 0; i < l.getLineCount(); i++)
      w = Math.max(w, l.getLineWidth(i));
    int bw = Math.min(MAX_WIDTH, Math.max(320, (int)w + 2 * pad));
    int bh = Math.min(MAX_HEIGHT, l.getHeight() + 2 * pad);
    Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(colors[0]);
    c.translate((bw - l.getWidth()) / 2f, pad);
    l.draw(c);
    return b;
  }

  /** Whether a word doesn't fit on a line. */
  static boolean cuts_word(String text, Layout l)
  {
    for (int i = 1; i < l.getLineCount(); i++)
    {
      int s = l.getLineStart(i);
      if (s > 0 && s < text.length() && Character.isLetter(text.charAt(s))
          && Character.isLetter(text.charAt(s - 1)))
        return true;
    }
    return false;
  }

  /** Save into a file that other apps can read when it's sent to them. */
  static Uri save(Context ctx, Bitmap b) throws Exception
  {
    File d = new File(ctx.getCacheDir(), "pictures");
    d.mkdirs();
    File[] old = d.listFiles();
    if (old != null && old.length > 20)
    {
      Arrays.sort(old); // By date
      for (int i = 0; i < old.length - 10; i++)
        old[i].delete();
    }
    File f = new File(d, System.currentTimeMillis() + ".png");
    FileOutputStream out = new FileOutputStream(f);
    try { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
    finally { out.close(); }
    return FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".pictures", f);
  }
}

package juloo.keyboard2.editor;

import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** A note on A4 pages. The fonts are included in the PDF. */
final class NotePdf
{
  static final int WIDTH = 595, HEIGHT = 842, MARGIN = 48;

  final StaticLayout _layout;
  /** First line of each page, and the number of lines at the end. */
  final List<Integer> _pages = new ArrayList<Integer>();

  /** [text] might contain [FontSpan]s. */
  NotePdf(CharSequence text, Typeface font, float size)
  {
    TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    p.setTypeface(font);
    p.setTextSize(size);
    p.setColor(0xFF000000);
    _layout = new StaticLayout(text, p, WIDTH - 2 * MARGIN,
        Layout.Alignment.ALIGN_NORMAL, 1.15f, 0f, true);
    int room = HEIGHT - 2 * MARGIN;
    int first = 0;
    _pages.add(0);
    for (int i = 0; i < _layout.getLineCount(); i++)
      if (i > first && _layout.getLineBottom(i) - _layout.getLineTop(first) > room)
      {
        first = i;
        _pages.add(i);
      }
    _pages.add(_layout.getLineCount());
  }

  int page_count() { return _pages.size() - 1; }

  void draw_page(Canvas c, int page)
  {
    int top = _layout.getLineTop(_pages.get(page));
    int bottom = _layout.getLineBottom(_pages.get(page + 1) - 1);
    c.save();
    // Letters can go a bit out of their line, but not lines of other pages
    c.clipRect(0, page == 0 ? 0 : MARGIN, WIDTH, MARGIN + bottom - top
        + (page == page_count() - 1 ? MARGIN : 0));
    c.translate(MARGIN, MARGIN - top);
    _layout.draw(c);
    c.restore();
  }

  void write(OutputStream out) throws IOException
  {
    PdfDocument d = new PdfDocument();
    try
    {
      for (int i = 0; i < page_count(); i++)
      {
        PdfDocument.Page p = d.startPage(
            new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, i + 1).create());
        draw_page(p.getCanvas(), i);
        d.finishPage(p);
      }
      d.writeTo(out);
    }
    finally { d.close(); }
  }
}

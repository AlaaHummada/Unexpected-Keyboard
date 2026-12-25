package juloo.keyboard2.editor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Scroller;
import juloo.keyboard2.art.KeysFont;
import juloo.keyboard2.designer.Style;

/** The text area of the editor: line numbers, optional wrapping, undo. */
public final class CodeEditText extends EditText implements TextWatcher
{
  interface Listener
  {
    /** The text or the position of the cursor changed. */
    void on_edited(boolean text_changed);
  }

  final Style _s;
  final Paint _num = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Paint _line = new Paint();
  final LineIndex _lines = new LineIndex();
  final EditHistory _history = new EditHistory();
  Listener _listener = null;
  boolean _show_numbers = true;
  boolean _wrap = true;
  int _gutter = 0;
  /** The text is being changed by undo or by loading. */
  boolean _quiet = false;
  /** Text about to be replaced. */
  String _removed = "";
  java.util.List<EditHistory.Font> _removed_fonts = null;
  /** Text just typed, must be in the font [_typed_font]. */
  int _typed_start = 0, _typed_end = 0;
  String _typed_font = null;
  /** Offset after a new line that was just typed, -1 otherwise. */
  int _indent_at = -1;
  boolean _joined = false;
  /** Font of the text that isn't in a [FontSpan]. */
  String _note_font = "";
  /** Font chosen for what will be typed at [_next_at], [null] for the note's
      font. [_next_at] is -1 if there's none. */
  String _next_font = null;
  int _next_at = -1;
  final Scroller _scroller;
  final GestureDetector _gestures;

  public CodeEditText(Context ctx, Style s)
  {
    super(ctx);
    _s = s;
    setInputType(InputType.TYPE_CLASS_TEXT
        | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI
        | EditorInfo.IME_FLAG_NO_FULLSCREEN);
    setPrivateImeOptions(KeysFont.IME_OPTION);
    setGravity(Gravity.TOP | Gravity.START);
    setBackgroundColor(s.bg);
    setTextColor(s.text);
    setHintTextColor(s.sub);
    setVerticalScrollBarEnabled(true);
    setSaveEnabled(false); // Saved by [EditorStore]
    if (android.os.Build.VERSION.SDK_INT >= 26)
      setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    _num.setTextAlign(Paint.Align.RIGHT);
    _scroller = new Scroller(ctx);
    setScroller(_scroller);
    _gestures = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
      @Override
      public boolean onFling(MotionEvent _a, MotionEvent _b, float vx, float vy)
      {
        fling(vx, vy);
        return false;
      }
    });
    addTextChangedListener(this);
    update_gutter();
  }

  /** Options */

  void set_options(boolean wrap, boolean numbers, Typeface font, float size)
  {
    _wrap = wrap;
    _show_numbers = numbers;
    setTypeface(font);
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    setHorizontallyScrolling(!wrap);
    // Makes the text view call [getTextDirectionHeuristic]
    setTextDirection(wrap ? TEXT_DIRECTION_FIRST_STRONG : TEXT_DIRECTION_LTR);
    if (wrap)
      scrollTo(0, getScrollY());
    update_gutter();
    invalidate();
  }

  /** Without wrapping, a line is as wide as needed: aligning Arabic to the
      right would put it very far away. The app doesn't declare that it
      supports right-to-left layouts, [setTextDirection] has no effect. */
  @Override
  public android.text.TextDirectionHeuristic getTextDirectionHeuristic()
  {
    return _wrap ? android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR
      : android.text.TextDirectionHeuristics.LTR;
  }

  /** Font of what will be typed at the cursor, [null] for the note's font. */
  String typing_font()
  {
    int a = Math.max(0, getSelectionStart()), b = Math.max(0, getSelectionEnd());
    return typing_font(Math.min(a, b), Math.max(a, b));
  }

  private String typing_font(int a, int b)
  {
    return (a == b && a == _next_at) ? _next_font : FontSpan.typing(getText(), a, b);
  }

  /** What's typed next is in this font, until the cursor is moved. */
  void set_next_font(String id)
  {
    _next_at = Math.max(0, getSelectionEnd());
    _next_font = id;
    if (hasSelection())
      setSelection(_next_at);
  }

  /** The keys of the keyboard are drawn in the font at the cursor. */
  void update_keys_font()
  {
    String id = typing_font();
    KeysFont.set(id == null ? _note_font : id);
  }

  @Override
  public android.view.inputmethod.InputConnection onCreateInputConnection(EditorInfo info)
  {
    update_keys_font();
    return super.onCreateInputConnection(info);
  }

  /** Loading */

  /** [fonts] is from [FontSpan.save]. */
  void load(String text, int cursor, String fonts)
  {
    Listener l = _listener;
    _listener = null; // Not an edit
    _quiet = true;
    _next_at = -1;
    setText(text);
    FontSpan.load(getContext(), getText(), fonts);
    _quiet = false;
    _history.clear();
    _lines.update(getText());
    update_gutter();
    setSelection(Math.max(0, Math.min(cursor, length())));
    _listener = l;
  }

  /** Undo */

  boolean undo()
  {
    if (!_history.can_undo())
      return false;
    EditHistory.Edit e;
    do
    {
      e = _history.undo();
      if (e != null)
      {
        apply(e.start, e.inserted.length(), e.removed);
        if (e.fonts != null)
          for (EditHistory.Font f : e.fonts)
            FontSpan.apply(getContext(), getText(), e.start + f.start,
                e.start + f.end, f.id);
      }
    } while (e != null && e.joined);
    return true;
  }

  boolean redo()
  {
    if (!_history.can_redo())
      return false;
    do
    {
      EditHistory.Edit e = _history.redo();
      apply(e.start, e.removed.length(), e.inserted);
    } while (_history.redo_joined());
    return true;
  }

  private void apply(int start, int len, String s)
  {
    _quiet = true;
    getText().replace(start, start + len, s);
    _quiet = false;
    setSelection(start + s.length());
  }

  @Override
  public boolean onTextContextMenuItem(int id)
  {
    if (id == android.R.id.undo) { undo(); return true; }
    if (id == android.R.id.redo) { redo(); return true; }
    return super.onTextContextMenuItem(id);
  }

  @Override
  public boolean onKeyShortcut(int code, KeyEvent ev)
  {
    if (ev.isCtrlPressed() && !ev.isAltPressed())
    {
      if (code == KeyEvent.KEYCODE_Y
          || (code == KeyEvent.KEYCODE_Z && ev.isShiftPressed()))
      {
        redo();
        return true;
      }
      if (code == KeyEvent.KEYCODE_Z)
      {
        undo();
        return true;
      }
    }
    return super.onKeyShortcut(code, ev);
  }

  /** Changes of the text */

  @Override
  public void beforeTextChanged(CharSequence s, int start, int count, int after)
  {
    if (_quiet)
      return;
    _removed = s.subSequence(start, start + count).toString();
    _removed_fonts = (count > 0 && s instanceof android.text.Spanned)
      ? FontSpan.list((android.text.Spanned)s, start, start + count) : null;
    _typed_start = start;
    _typed_end = start + after;
    _typed_font = typing_font(start, start + count);
  }

  // Also declared by TextView, which calls it from its constructor.
  @Override
  public void onTextChanged(CharSequence s, int start, int before, int count)
  {
    if (_quiet || _history == null || _removed == null)
      return;
    String inserted = s.subSequence(start, start + count).toString();
    String removed = _removed;
    _removed = null; // Called twice, by TextView and as a TextWatcher
    _history.record(start, removed, inserted, _joined, _removed_fonts);
    _indent_at = (!_joined && inserted.equals("\n")) ? start + 1 : -1;
  }

  @Override
  public void afterTextChanged(Editable s)
  {
    // Typing over the beginning of a part would lose its font
    if (!_quiet && _typed_start < _typed_end)
    {
      int a = _typed_start, b = Math.min(_typed_end, s.length());
      _typed_end = a;
      if (a < b && !FontSpan.is(s, a, b, _typed_font))
        FontSpan.apply(getContext(), s, a, b, _typed_font);
    }
    _lines.update(s);
    update_gutter();
    if (_indent_at >= 0 && !_quiet)
    {
      int at = _indent_at;
      _indent_at = -1;
      String indent = indentation(s, _lines.start(_lines.line_at(at - 1)), at - 1);
      if (indent.length() > 0)
      {
        _joined = true;
        s.insert(at, indent);
        _joined = false;
        return; // Called again by [insert]
      }
    }
    if (_listener != null)
      _listener.on_edited(true);
  }

  /** Spaces at the beginning of the line between [start] and [end]. */
  static String indentation(CharSequence s, int start, int end)
  {
    int i = start;
    while (i < end && (s.charAt(i) == ' ' || s.charAt(i) == '\t'))
      i++;
    return s.subSequence(start, i).toString();
  }

  @Override
  protected void onSelectionChanged(int a, int b)
  {
    super.onSelectionChanged(a, b);
    if (a != b || a != _next_at)
      _next_at = -1;
    if (_listener != null)
      _listener.on_edited(false);
  }

  /** Line numbers */

  private void update_gutter()
  {
    int pad = _s.dp(10);
    _num.setTextSize(getTextSize() * 0.8f);
    _num.setTypeface(Typeface.MONOSPACE);
    int digits = Math.max(2, Integer.toString(_lines.count()).length());
    _gutter = _show_numbers
      ? (int)Math.ceil(_num.measureText("0") * digits) + _s.dp(12) : 0;
    int left = _show_numbers ? _gutter + _s.dp(6) : pad;
    if (getPaddingLeft() != left || getPaddingTop() != pad)
      setPadding(left, pad, pad, pad);
  }

  @Override
  protected void onDraw(Canvas c)
  {
    super.onDraw(c);
    Layout l = getLayout();
    if (!_show_numbers || l == null)
      return;
    // The text scrolls sideways under the numbers
    float x = getScrollX();
    int top = getScrollY(), bottom = top + getHeight();
    _line.setColor(_s.panel);
    c.drawRect(x, top, x + _gutter, bottom, _line);
    int current = _lines.line_at(Math.max(0, getSelectionStart()));
    int offset = getTotalPaddingTop();
    for (int i = l.getLineForVertical(Math.max(0, top - offset));
        i < l.getLineCount(); i++)
    {
      if (l.getLineTop(i) + offset > bottom)
        break;
      int start = l.getLineStart(i);
      int n = _lines.line_at(start);
      if (_lines.start(n) != start)
        continue; // Rest of a wrapped line
      _num.setColor(n == current ? _s.accent : _s.sub);
      c.drawText(Integer.toString(n + 1), x + _gutter - _s.dp(6),
          l.getLineBaseline(i) + offset, _num);
    }
  }

  /** Scrolling with inertia, which text boxes don't have. */

  @Override
  public boolean onTouchEvent(MotionEvent ev)
  {
    if (ev.getActionMasked() == MotionEvent.ACTION_DOWN)
      _scroller.forceFinished(true);
    _gestures.onTouchEvent(ev);
    return super.onTouchEvent(ev);
  }

  private void fling(float vx, float vy)
  {
    Layout l = getLayout();
    if (l == null || hasSelection())
      return;
    int max_y = Math.max(0, l.getHeight() + getTotalPaddingTop()
        + getTotalPaddingBottom() - getHeight());
    int max_x = 0;
    if (!_wrap)
      for (int i = l.getLineForVertical(getScrollY());
          i < l.getLineCount() && l.getLineTop(i) < getScrollY() + getHeight(); i++)
        max_x = Math.max(max_x, (int)l.getLineRight(i)
            + getTotalPaddingLeft() + getTotalPaddingRight() - getWidth());
    max_x = Math.max(max_x, getScrollX());
    _scroller.fling(getScrollX(), getScrollY(),
        _wrap ? 0 : (int)-vx, (int)-vy, 0, max_x, 0, max_y);
    invalidate();
  }
}

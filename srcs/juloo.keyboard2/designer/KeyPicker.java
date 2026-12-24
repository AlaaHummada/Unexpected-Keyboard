package juloo.keyboard2.designer;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import juloo.keyboard2.KeyValue;
import juloo.keyboard2.R;

/** Dialog to choose what a key does: type any text into the box or pick a
    special key from the list. The same box searches the list. */
final class KeyPicker
{
  interface Callback
  {
    /** [key] is the name of the key, [null] to clear. */
    void on_picked(String key);
  }

  /** A line of the list. */
  static final class Item
  {
    static final int TITLE = 0, KEY = 1;
    final int type;
    final String key;
    final String text;
    Item(int t, String k, String s) { type = t; key = k; text = s; }
  }

  static AlertDialog show(Context ctx, final Style s, String title,
      final String current, boolean can_clear, final Callback cb)
  {
    LinearLayout box = new LinearLayout(ctx);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(s.dp(20), s.dp(8), s.dp(20), 0);
    final EditText input = edit(ctx, R.string.designer_pick_hint);
    final EditText label = edit(ctx, R.string.designer_label_hint);
    box.addView(input);
    box.addView(label);
    String cur_text = null;
    if (current != null)
    {
      cur_text = LayoutModel.text_of(current);
      KeyValue kv = KeyValue.getKeyByName(LayoutModel.strip_loc(current));
      if (cur_text != null)
      {
        input.setText(cur_text);
        if (!cur_text.equals(kv.getString()))
          label.setText(kv.getString());
      }
    }
    final List<Item> items = new ArrayList<Item>();
    final Adapter adapter = new Adapter(ctx, s, items);
    final int max_height = s.dp(360);
    // As tall as possible without going under the on-screen keyboard
    final ListView list = new ListView(ctx) {
      @Override
      protected void onMeasure(int ws, int hs)
      {
        int h = max_height;
        if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED)
          h = Math.min(h, MeasureSpec.getSize(hs));
        super.onMeasure(ws, MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
      }
    };
    list.setAdapter(adapter);
    list.setDivider(null);
    box.addView(list, new LinearLayout.LayoutParams(-1, -2));
    final String prefilled = cur_text;
    final Runnable refresh = new Runnable() {
      public void run()
      {
        String t = input.getText().toString();
        label.setVisibility(t.length() > 0 ? View.VISIBLE : View.GONE);
        fill(s.ctx, items, t, label.getText().toString(), current,
            t.equals(prefilled));
        adapter.notifyDataSetChanged();
      }
    };
    refresh.run();
    TextWatcher w = new TextWatcher() {
      public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
      public void onTextChanged(CharSequence c, int a, int b, int d) {}
      public void afterTextChanged(Editable e) { refresh.run(); }
    };
    input.addTextChangedListener(w);
    label.addTextChangedListener(w);
    AlertDialog.Builder b = new AlertDialog.Builder(ctx)
      .setTitle(title)
      .setView(box)
      .setNegativeButton(android.R.string.cancel, null);
    if (can_clear && current != null)
      b.setNeutralButton(R.string.designer_clear, new DialogInterface.OnClickListener() {
        public void onClick(DialogInterface _d, int _w) { cb.on_picked(null); }
      });
    final AlertDialog dialog = b.create();
    list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
      public void onItemClick(AdapterView<?> _p, View _v, int pos, long _id)
      {
        Item it = items.get(pos);
        if (it.type != Item.KEY)
          return;
        dialog.dismiss();
        cb.on_picked(it.key);
      }
    });
    input.selectAll();
    input.requestFocus();
    dialog.getWindow().setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    dialog.show();
    return dialog;
  }

  static EditText edit(Context ctx, int hint)
  {
    EditText e = new EditText(ctx);
    e.setHint(hint);
    e.setSingleLine(true);
    // No suggestions or corrections, the text is used as it is.
    e.setInputType(InputType.TYPE_CLASS_TEXT
        | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    return e;
  }

  /** Compute the lines of the list. */
  static void fill(Context ctx, List<Item> items, String text, String label,
      String current, boolean unchanged)
  {
    items.clear();
    if (current != null && current.startsWith("loc "))
      items.add(new Item(Item.KEY, LayoutModel.strip_loc(current),
            ctx.getString(R.string.designer_always_show)));
    if (text.length() > 0)
    {
      items.add(new Item(Item.KEY, LayoutModel.encode_text(text, label),
            ctx.getString(R.string.designer_type_text, text)));
      if (is_key_code(text) && KeyCatalog.describe(text) == null)
        items.add(new Item(Item.KEY, text,
              ctx.getString(R.string.designer_key_code, text)));
    }
    // The current text isn't a search
    String query = unchanged ? "" : text;
    for (KeyCatalog.Entry e : KeyCatalog.search(query))
      items.add(new Item(e.key == null ? Item.TITLE : Item.KEY, e.key, e.descr));
  }

  /** Whether [text] is the name of a special key or describes one. */
  static boolean is_key_code(String text)
  {
    if (text.startsWith("loc "))
      return true;
    KeyValue kv = KeyValue.getKeyByName(text);
    return !kv.equals(KeyValue.makeStringKey(text));
  }

  static final class Adapter extends BaseAdapter
  {
    final Context _ctx;
    final Style _s;
    final List<Item> _items;

    Adapter(Context ctx, Style s, List<Item> items)
    {
      _ctx = ctx;
      _s = s;
      _items = items;
    }

    public int getCount() { return _items.size(); }
    public Object getItem(int i) { return _items.get(i); }
    public long getItemId(int i) { return i; }
    @Override public int getViewTypeCount() { return 2; }
    @Override public int getItemViewType(int i) { return _items.get(i).type; }
    @Override public boolean areAllItemsEnabled() { return false; }
    @Override public boolean isEnabled(int i) { return _items.get(i).type == Item.KEY; }

    public View getView(int i, View v, ViewGroup _parent)
    {
      Item it = _items.get(i);
      if (it.type == Item.TITLE)
      {
        TextView t = (v != null) ? (TextView)v : _s.text("", 13, _s.accent);
        t.setText(it.text);
        t.setPadding(_s.dp(4), _s.dp(14), 0, _s.dp(4));
        return t;
      }
      LinearLayout l = (LinearLayout)v;
      if (l == null)
      {
        l = new LinearLayout(_ctx);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(_s.dp(48));
        l.addView(new IconView(_ctx, _s), _s.dp(52), _s.dp(40));
        TextView t = _s.text("", 15, _s.text);
        t.setPadding(_s.dp(12), 0, 0, 0);
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
      }
      ((IconView)l.getChildAt(0)).set(it.key);
      ((TextView)l.getChildAt(1)).setText(it.text);
      return l;
    }
  }

  /** A small key showing a symbol. */
  static final class IconView extends View
  {
    final Style _s;
    KeyValue _kv = null;

    IconView(Context ctx, Style s) { super(ctx); _s = s; }

    void set(String key)
    {
      _kv = KeyValue.getKeyByName(LayoutModel.strip_loc(key));
      invalidate();
    }

    @Override
    protected void onDraw(Canvas c)
    {
      RectF r = new RectF(1, 1, getWidth() - 1, getHeight() - 1);
      _s.fill(c, r, _s.dp(7), _s.key_action);
      if (_kv != null)
        _s.symbol(c, _kv, r.centerX(), r.centerY(), _s.dp(17),
            r.width() - _s.dp(8), _s.text);
    }
  }
}

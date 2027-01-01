package com.ysh.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.os.Build;
import android.os.Bundle;
import android.view.DragEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class HomeShortcutsActivity extends Activity {
    private List<HomeShortcutStore.Item> items = new ArrayList<>();
    private BaseAdapter adapter;
    private ListView listView;
    private int dragFrom = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home_shortcuts);

        ImageButton backBtn = findViewById(R.id.backButton);
        if (backBtn != null) backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        Button addBtn = findViewById(R.id.addShortcutButton);
        listView = findViewById(R.id.shortcutListView);

        items = new ArrayList<>(HomeShortcutStore.get(this));

        adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int p) { return items.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override
            public View getView(final int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = getLayoutInflater().inflate(R.layout.list_item_home_shortcut, parent, false);
                }
                TextView t1 = convertView.findViewById(R.id.shortcutTitle);
                TextView t2 = convertView.findViewById(R.id.shortcutUrl);
                View handle = convertView.findViewById(R.id.dragHandle);
                HomeShortcutStore.Item it = items.get(position);
                t1.setText(it.title);
                t2.setText(it.url);
                convertView.setAlpha(position == dragFrom ? 0.3f : 1f);

                final View row = convertView;
                if (handle != null) {
                    handle.setOnLongClickListener(new View.OnLongClickListener() {
                        @Override public boolean onLongClick(View v) {
                            startRowDrag(row, position);
                            return true;
                        }
                    });
                }
                return convertView;
            }
        };
        listView.setAdapter(adapter);

        // 点击编辑
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showEditDialog(position);
            }
        });

        // 长按也可编辑（满足“长按编辑”）
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                showEditDialog(position);
                return true;
            }
        });

        listView.setOnDragListener(new View.OnDragListener() {
            @Override public boolean onDrag(View v, DragEvent event) {
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_STARTED:
                        return true;
                    case DragEvent.ACTION_DRAG_LOCATION: {
                        int y = (int) event.getY();
                        int pos = listView.pointToPosition(0, y);
                        if (pos == AdapterView.INVALID_POSITION) {
                            if (y >= listView.getHeight() - dp(8)) pos = items.size() - 1;
                            else if (y <= dp(8)) pos = 0;
                        }
                        if (pos != AdapterView.INVALID_POSITION && dragFrom != -1 && pos != dragFrom) {
                            HomeShortcutStore.Item moved = items.remove(dragFrom);
                            items.add(pos, moved);
                            dragFrom = pos;
                            HomeShortcutStore.save(HomeShortcutsActivity.this, items);
                            adapter.notifyDataSetChanged();
                        }
                        return true;
                    }
                    case DragEvent.ACTION_DROP:
                    case DragEvent.ACTION_DRAG_ENDED:
                        dragFrom = -1;
                        HomeShortcutStore.save(HomeShortcutsActivity.this, items);
                        adapter.notifyDataSetChanged();
                        return true;
                    default:
                        return true;
                }
            }
        });

        if (addBtn != null) addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEditDialog(-1); }
        });
    }

    private void startRowDrag(View row, int position) {
        dragFrom = position;
        adapter.notifyDataSetChanged();
        ClipData data = ClipData.newPlainText("drag", String.valueOf(position));
        View.DragShadowBuilder shadow = new View.DragShadowBuilder(row);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            row.startDragAndDrop(data, shadow, position, 0);
        } else {
            row.startDrag(data, shadow, position, 0);
        }
    }

    private EditText makeM3Input(String hint, String value) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setTextColor(0xFFE6E1E5);
        et.setHintTextColor(0xFF938F99);
        et.setBackgroundResource(R.drawable.input_bg_m3);
        int p = dp(14);
        et.setPadding(p, p, p, p);
        et.setTextSize(15f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        et.setLayoutParams(lp);
        return et;
    }

    private void styleM3Dialog(AlertDialog dialog) {
        try {
            if (dialog.getWindow() != null) dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg_m3);
            if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(0xFFD0BCFF);
            if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFFCAC4D0);
            if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(0xFFF2B8B5);
        } catch (Exception ignored) {}
    }

    private void showEditDialog(final int index) {
        final boolean isEdit = index >= 0 && index < items.size();
        final HomeShortcutStore.Item current = isEdit ? items.get(index) : new HomeShortcutStore.Item("", "");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(12), pad, dp(4));

        TextView sub = new TextView(this);
        sub.setText(isEdit ? "修改名称或地址" : "添加到主页的快捷入口");
        sub.setTextColor(0xFFCAC4D0);
        sub.setTextSize(13f);
        box.addView(sub);

        final EditText titleInput = makeM3Input("名称", current.title);
        final EditText urlInput = makeM3Input("网址 (https://...)", current.url);
        box.addView(titleInput);
        box.addView(urlInput);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(isEdit ? "编辑快捷方式" : "添加快捷方式");
        b.setView(box);
        b.setPositiveButton("保存", new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface dialog, int which) {
                String title = titleInput.getText().toString().trim();
                String url = urlInput.getText().toString().trim();
                if (url.isEmpty()) {
                    Toast.makeText(HomeShortcutsActivity.this, "网址不能为空", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    url = "https://" + url;
                }
                if (title.isEmpty()) title = url;
                if (isEdit) {
                    items.get(index).title = title;
                    items.get(index).url = url;
                } else {
                    items.add(new HomeShortcutStore.Item(title, url));
                }
                HomeShortcutStore.save(HomeShortcutsActivity.this, items);
                adapter.notifyDataSetChanged();
            }
        });
        if (isEdit) {
            b.setNeutralButton("删除", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface dialog, int which) {
                    items.remove(index);
                    HomeShortcutStore.save(HomeShortcutsActivity.this, items);
                    adapter.notifyDataSetChanged();
                }
            });
        }
        b.setNegativeButton("取消", null);
        final AlertDialog dialog = b.create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) { styleM3Dialog(dialog); }
        });
        dialog.show();
    }

    private int dp(int v) {
        float d = getResources().getDisplayMetrics().density;
        return (int) (v * d + 0.5f);
    }
}

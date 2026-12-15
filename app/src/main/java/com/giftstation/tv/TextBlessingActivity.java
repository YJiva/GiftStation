package com.giftstation.tv;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class TextBlessingActivity extends BaseActivity {
    private EditText senderInput;
    private EditText messageInput;
    private ListView listView;
    private TextView wrapButton;
    private List<WrapStyle> wraps = new ArrayList<>();
    private int wrapIndex;
    private final List<Blessing> shown = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_text_blessing);

        senderInput = findViewById(R.id.senderInput);
        messageInput = findViewById(R.id.messageInput);
        listView = findViewById(R.id.blessingList);
        wrapButton = findViewById(R.id.btnWrap);

        Banquet active = BanquetStore.getActive();
        GiftTheme theme = ThemeRegistry.get(active == null
                ? ThemeRegistry.defaultThemeId() : active.themeId);
        wraps = new ArrayList<>(theme.wraps());
        wrapIndex = 0;
        for (int i = 0; i < wraps.size(); i++) {
            if (wraps.get(i).id.equals(theme.defaultWrapId())) {
                wrapIndex = i;
                break;
            }
        }
        wrapButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!wraps.isEmpty()) {
                    wrapIndex = (wrapIndex + 1) % wraps.size();
                    updateWrapButton();
                }
            }
        });
        updateWrapButton();

        findViewById(R.id.btnAddBlessing).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addBlessing();
            }
        });
        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < shown.size()) {
                    confirmDelete(shown.get(position));
                }
            }
        });
        reload();
        messageInput.requestFocus();
    }

    private void updateWrapButton() {
        if (wrapButton != null && !wraps.isEmpty()) {
            wrapButton.setText(wraps.get(wrapIndex).name);
        }
    }

    private void addBlessing() {
        String sender = senderInput.getText().toString().trim();
        if (sender.isEmpty()) {
            sender = "匿名朋友";
        }
        if (sender.length() > 24) {
            sender = sender.substring(0, 24);
        }
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) {
            Toast.makeText(this, "请先写下祝福内容", Toast.LENGTH_SHORT).show();
            return;
        }
        if (message.length() > 300) {
            message = message.substring(0, 300);
        }
        String wrapId = wraps.isEmpty() ? null : wraps.get(wrapIndex).id;
        Banquet active = BanquetStore.getActive();
        BlessingStore.addNew(active == null ? 0L : active.id,
                Blessing.TYPE_TEXT, sender, message, null, wrapId, 0L);
        messageInput.setText("");
        hideKeyboard();
        Toast.makeText(this, "礼物已放到圣诞树下", Toast.LENGTH_SHORT).show();
        reload();
    }

    private void reload() {
        shown.clear();
        List<Blessing> all = BlessingStore.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            Blessing blessing = all.get(i);
            if (Blessing.TYPE_TEXT.equals(blessing.type)) {
                shown.add(blessing);
            }
        }
        List<String> lines = new ArrayList<>();
        for (Blessing blessing : shown) {
            String who = blessing.sender == null || blessing.sender.trim().isEmpty()
                    ? "匿名朋友" : blessing.sender;
            lines.add(who + "：" + blessing.message);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, R.layout.item_text_blessing, R.id.itemText, lines);
        listView.setAdapter(adapter);
    }

    private void confirmDelete(final Blessing blessing) {
        if (blessing == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("删除这份本地礼物")
                .setMessage("确定删除这份礼物吗？\n\n" + blessing.displayText())
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        BlessingStore.remove(blessing.id);
                        reload();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }
}

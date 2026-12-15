package com.giftstation.tv;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 右、右、左、左进入的历史宴会列表。
 * 列表只显示不是当前宴会的旧宴会；OK 弹出查看礼物 / 删除宴会。
 */
public class HistoryActivity extends BaseActivity {
    private final List<Banquet> events = new ArrayList<>();
    private ListView listView;
    private TextView emptyText;
    private TextView manageUrl;
    private HistoryAdapter adapter;
    private boolean initialFocusRequested;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        listView = findViewById(R.id.historyList);
        emptyText = findViewById(R.id.historyEmpty);
        manageUrl = findViewById(R.id.historyManageUrl);

        adapter = new HistoryAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < events.size()) {
                    showActions(events.get(position));
                }
            }
        });
        reload();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !initialFocusRequested && listView != null && !events.isEmpty()) {
            initialFocusRequested = true;
            listView.requestFocus();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        long activeId = SettingsStore.getActiveBanquetId();
        events.clear();
        for (Banquet banquet : BanquetStore.all()) {
            if (banquet.id != activeId) {
                events.add(banquet);
            }
        }
        Collections.sort(events, new Comparator<Banquet>() {
            @Override
            public int compare(Banquet a, Banquet b) {
                int c = Long.compare(b.createdAt, a.createdAt);
                if (c != 0) {
                    return c;
                }
                return Long.compare(b.id, a.id);
            }
        });
        adapter.notifyDataSetChanged();
        boolean empty = events.isEmpty();
        emptyText.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        String url = AdminServer.getUrl(this);
        manageUrl.setText(url == null
                ? "管理页：请先连接网络"
                : "新建 / 管理宴会、礼物和背景音乐：" + url);
    }

    private void showActions(final Banquet banquet) {
        String[] actions = {"查看历史礼物", "删除宴会"};
        new AlertDialog.Builder(this)
                .setTitle(banquet.name)
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            Intent intent = new Intent(HistoryActivity.this, HistoryDetailActivity.class);
                            intent.putExtra(MainActivity.EXTRA_EVENT_ID, banquet.id);
                            startActivity(intent);
                        } else if (which == 1) {
                            confirmDelete(banquet);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmDelete(final Banquet banquet) {
        int giftCount = BlessingStore.countForEvent(banquet.id);
        new AlertDialog.Builder(this)
                .setTitle("删除宴会")
                .setMessage("确定删除「" + banquet.name + "」吗？\n\n这场宴会的 "
                        + giftCount + " 份礼物、媒体文件和背景音乐都会一并删除，且无法恢复。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        BanquetStore.delete(banquet.id);
                        Toast.makeText(HistoryActivity.this, "宴会已删除", Toast.LENGTH_SHORT).show();
                        reload();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private class HistoryAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return events.size();
        }

        @Override
        public Object getItem(int position) {
            return events.get(position);
        }

        @Override
        public long getItemId(int position) {
            return events.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(HistoryActivity.this)
                        .inflate(R.layout.item_history, parent, false);
            }
            Banquet banquet = events.get(position);
            TextView title = convertView.findViewById(R.id.historyTitle);
            TextView line1 = convertView.findViewById(R.id.historyLine1);
            TextView line2 = convertView.findViewById(R.id.historyLine2);
            title.setText(banquet.name);

            String unlock = banquet.unlockAt > 0L
                    ? TimeUtil.formatFriendly(banquet.unlockAt) : "未设置";
            line1.setText("礼物开启：" + unlock + " · 礼物 " + BlessingStore.countForEvent(banquet.id) + " 份");

            String layout = (banquet.prepareStart > 0L && banquet.prepareEnd > banquet.prepareStart)
                    ? TimeUtil.formatFriendly(banquet.prepareStart) + " - "
                    + TimeUtil.formatFriendly(banquet.prepareEnd)
                    : "未设置";
            String bgm = banquet.bgmName == null || banquet.bgmName.isEmpty()
                    ? "" : " · 背景音乐：" + banquet.bgmName;
            line2.setText("布置时间：" + layout + bgm);
            return convertView;
        }
    }
}

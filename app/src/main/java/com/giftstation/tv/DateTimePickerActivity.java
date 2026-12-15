package com.giftstation.tv;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * 电视遥控器专用的日历 + 时间选择器。
 * 支持按 D-pad 在月历中移动，以及“现在 / 1小时后 / 1天后”快捷选择。
 */
public class DateTimePickerActivity extends BaseActivity {
    public static final String EXTRA_INITIAL_MILLIS = "initial_millis";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_RESULT_MILLIS = "millis";

    private TableLayout calendarTable;
    private TextView monthLabel;
    private TextView pickerValue;
    private TimePicker timePicker;

    private final Calendar selected = Calendar.getInstance();
    private final List<DayCell> dayCells = new ArrayList<>();
    private int displayYear;
    private int displayMonth;
    private boolean initialFocusRequested;

    private static class DayCell {
        final int year;
        final int month;
        final int day;
        final TextView view;

        DayCell(int year, int month, int day, TextView view) {
            this.year = year;
            this.month = month;
            this.day = day;
            this.view = view;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_datetime_picker);

        TextView title = findViewById(R.id.pickerTitle);
        pickerValue = findViewById(R.id.pickerValue);
        monthLabel = findViewById(R.id.monthLabel);
        calendarTable = findViewById(R.id.calendarTable);
        timePicker = findViewById(R.id.timePicker);

        long initial = getIntent().getLongExtra(EXTRA_INITIAL_MILLIS, 0L);
        if (initial <= 0L) {
            initial = System.currentTimeMillis();
        }
        selected.setTimeInMillis(initial);
        selected.set(Calendar.SECOND, 0);
        selected.set(Calendar.MILLISECOND, 0);
        displayYear = selected.get(Calendar.YEAR);
        displayMonth = selected.get(Calendar.MONTH);

        String extraTitle = getIntent().getStringExtra(EXTRA_TITLE);
        title.setText(extraTitle == null || extraTitle.isEmpty() ? "选择时间" : extraTitle);

        timePicker.setIs24HourView(true);
        timePicker.setHour(selected.get(Calendar.HOUR_OF_DAY));
        timePicker.setMinute(selected.get(Calendar.MINUTE));
        timePicker.setOnTimeChangedListener(new TimePicker.OnTimeChangedListener() {
            @Override
            public void onTimeChanged(TimePicker view, int hourOfDay, int minute) {
                updateSelectedText();
            }
        });

        findViewById(R.id.btnPrevMonth).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shiftMonth(-1);
            }
        });
        findViewById(R.id.btnNextMonth).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shiftMonth(1);
            }
        });
        findViewById(R.id.btnPresetNow).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyPreset(0L);
            }
        });
        findViewById(R.id.btnPreset1h).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyPreset(60L * 60L * 1000L);
            }
        });
        findViewById(R.id.btnPreset1d).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                applyPreset(24L * 60L * 60L * 1000L);
            }
        });
        findViewById(R.id.btnPickerCancel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btnPickerOk).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent data = new Intent();
                data.putExtra(EXTRA_RESULT_MILLIS, currentMillis());
                setResult(RESULT_OK, data);
                finish();
            }
        });

        rebuildCalendar();
        updateSelectedText();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !initialFocusRequested) {
            initialFocusRequested = true;
            calendarTable.post(new Runnable() {
                @Override
                public void run() {
                    focusSelectedDay();
                }
            });
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private int daysInMonth(int year, int month) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month, 1);
        return calendar.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    private void setSelectedDate(int year, int month, int day) {
        selected.set(Calendar.YEAR, year);
        selected.set(Calendar.MONTH, month);
        selected.set(Calendar.DAY_OF_MONTH, day);
    }

    private void rebuildCalendar() {
        monthLabel.setText(displayYear + "年" + (displayMonth + 1) + "月");
        calendarTable.removeAllViews();
        dayCells.clear();

        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(displayYear, displayMonth, 1);
        int firstDayOfWeek = first.get(Calendar.DAY_OF_WEEK); // Sunday=1
        int mondayOffset = (firstDayOfWeek + 5) % 7;
        int days = daysInMonth(displayYear, displayMonth);

        for (int week = 0; week < 6; week++) {
            TableRow row = new TableRow(this);
            row.setLayoutParams(new TableLayout.LayoutParams(
                    TableLayout.LayoutParams.MATCH_PARENT, TableLayout.LayoutParams.WRAP_CONTENT));
            for (int column = 0; column < 7; column++) {
                int index = week * 7 + column;
                int day = index - mondayOffset + 1;
                TableRow.LayoutParams params = new TableRow.LayoutParams(
                        0, dp(43), 1f);
                if (day < 1 || day > days) {
                    TextView blank = new TextView(this);
                    blank.setLayoutParams(params);
                    row.addView(blank);
                    continue;
                }
                final int cellYear = displayYear;
                final int cellMonth = displayMonth;
                final int cellDay = day;
                final TextView cell = new TextView(this);
                cell.setLayoutParams(params);
                cell.setGravity(Gravity.CENTER);
                cell.setText(String.valueOf(day));
                cell.setTextSize(16f);
                cell.setTextColor(getColorStateList(R.color.btn_text));
                cell.setFocusable(true);
                cell.setClickable(true);
                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        selectDay(cellYear, cellMonth, cellDay);
                    }
                });
                cell.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean hasFocus) {
                        if (hasFocus) {
                            selectDay(cellYear, cellMonth, cellDay);
                        }
                    }
                });
                row.addView(cell);
                dayCells.add(new DayCell(cellYear, cellMonth, cellDay, cell));
            }
            calendarTable.addView(row);
        }
        refreshDayStyles();
    }

    private void refreshDayStyles() {
        int sy = selected.get(Calendar.YEAR);
        int sm = selected.get(Calendar.MONTH);
        int sd = selected.get(Calendar.DAY_OF_MONTH);
        for (DayCell cell : dayCells) {
            boolean isSelected = cell.year == sy && cell.month == sm && cell.day == sd;
            cell.view.setBackgroundResource(isSelected
                    ? R.drawable.bg_day_selected : R.drawable.bg_day);
        }
    }

    private void selectDay(int year, int month, int day) {
        setSelectedDate(year, month, day);
        refreshDayStyles();
        updateSelectedText();
    }

    private void focusSelectedDay() {
        final int sy = selected.get(Calendar.YEAR);
        final int sm = selected.get(Calendar.MONTH);
        final int sd = selected.get(Calendar.DAY_OF_MONTH);
        for (DayCell cell : dayCells) {
            if (cell.year == sy && cell.month == sm && cell.day == sd) {
                final TextView target = cell.view;
                target.post(new Runnable() {
                    @Override
                    public void run() {
                        if (target.isAttachedToWindow()) {
                            target.requestFocus();
                        }
                    }
                });
                return;
            }
        }
    }

    private void shiftMonth(int delta) {
        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(displayYear, displayMonth, 1);
        first.add(Calendar.MONTH, delta);
        int targetYear = first.get(Calendar.YEAR);
        int targetMonth = first.get(Calendar.MONTH);
        int day = Math.min(selected.get(Calendar.DAY_OF_MONTH), daysInMonth(targetYear, targetMonth));
        displayYear = targetYear;
        displayMonth = targetMonth;
        setSelectedDate(targetYear, targetMonth, day);
        rebuildCalendar();
        updateSelectedText();
    }

    private void applyPreset(long offsetMs) {
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(System.currentTimeMillis() + offsetMs);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);
        selected.setTimeInMillis(target.getTimeInMillis());
        displayYear = selected.get(Calendar.YEAR);
        displayMonth = selected.get(Calendar.MONTH);
        timePicker.setHour(selected.get(Calendar.HOUR_OF_DAY));
        timePicker.setMinute(selected.get(Calendar.MINUTE));
        rebuildCalendar();
        updateSelectedText();
    }

    private long currentMillis() {
        Calendar result = (Calendar) selected.clone();
        result.set(Calendar.HOUR_OF_DAY, timePicker.getHour());
        result.set(Calendar.MINUTE, timePicker.getMinute());
        result.set(Calendar.SECOND, 0);
        result.set(Calendar.MILLISECOND, 0);
        return result.getTimeInMillis();
    }

    private void updateSelectedText() {
        if (pickerValue == null || timePicker == null) {
            return;
        }
        pickerValue.setText("已选择：" + TimeUtil.format(currentMillis()));
    }
}

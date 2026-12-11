package com.taskflow.ai;

import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.View;
import android.content.SharedPreferences;
import android.content.Intent;
import android.text.TextUtils;
import android.text.Editable;
import android.text.TextWatcher;
import com.google.firebase.database.*;
import java.util.*;

public class DashboardActivity extends Activity {

    EditText inputTask, etSearch;
    Button btnAdd, btnAI, btnSummary, btnShare, btnClearDone, btnPomodoro;
    Spinner spinnerPriority, spinnerCategory, spinnerFilter, spinnerSort;
    TextView tvStreak, tvProgress;
    ProgressBar progressBar;
    View barTodo, barDone, barHigh;
    ListView listView;

    ArrayList<String> tasks = new ArrayList<>();
    ArrayList<String> shown = new ArrayList<>();
    ArrayAdapter<String> adapter;
    SharedPreferences prefs;
    DatabaseReference dbRef;
    int pomodoroSec = 25 * 60;
    boolean timerRunning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.dashboard_layout);

        inputTask = findViewById(R.id.inputTask);
        etSearch = findViewById(R.id.etSearch);
        btnAdd = findViewById(R.id.btnAdd);
        btnAI = findViewById(R.id.btnAI);
        btnSummary = findViewById(R.id.btnSummary);
        btnShare = findViewById(R.id.btnShare);
        btnClearDone = findViewById(R.id.btnClearDone);
        btnPomodoro = findViewById(R.id.btnPomodoro);
        spinnerPriority = findViewById(R.id.spinnerPriority);
        spinnerCategory = findViewById(R.id.spinnerCategory);
        spinnerFilter = findViewById(R.id.spinnerFilter);
        spinnerSort = findViewById(R.id.spinnerSort);
        tvStreak = findViewById(R.id.tvStreak);
        tvProgress = findViewById(R.id.tvProgress);
        progressBar = findViewById(R.id.progressBar);
        barTodo = findViewById(R.id.barTodo);
        barDone = findViewById(R.id.barDone);
        barHigh = findViewById(R.id.barHigh);
        listView = findViewById(R.id.listView);

        prefs = getSharedPreferences("tasks", MODE_PRIVATE);
        String saved = prefs.getString("all_tasks", "");
        if (!saved.isEmpty()) tasks.addAll(Arrays.asList(saved.split("\n\n")));

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, shown);
        listView.setAdapter(adapter);
        refresh("");

        // Firebase Cloud
        try {
            dbRef = FirebaseDatabase.getInstance().getReference("tasks");
            dbRef.addValueEventListener(new ValueEventListener() {
                @Override public void onDataChange(DataSnapshot snap) {
                    if (snap.exists()) {
                        tasks.clear();
                        for (DataSnapshot c : snap.getChildren()) {
                            String t = c.child("title").getValue(String.class);
                            if (t != null) tasks.add(t);
                        }
                        saveToPhone();
                        refresh(etSearch.getText().toString());
                    }
                }
                @Override public void onCancelled(DatabaseError e) {}
            });
        } catch (Exception e) {}

        btnAdd.setOnClickListener(v -> {
            String t = inputTask.getText().toString().trim();
            if (TextUtils.isEmpty(t)) { Toast.makeText(this, "Type a task", Toast.LENGTH_SHORT).show(); return; }
            String pri = spinnerPriority.getSelectedItem().toString().replace("Priority: ", "");
            String cat = spinnerCategory.getSelectedItem().toString().replace("Category: ", "");
            String full = t + " [" + pri + " | " + cat + "]";
            tasks.add(0, full);
            saveToPhone(); saveToCloud(full); refresh("");
            inputTask.setText("");
        });

        btnAI.setOnClickListener(v -> {
            String t = inputTask.getText().toString().trim();
            if (TextUtils.isEmpty(t)) { Toast.makeText(this, "Type a big task first", Toast.LENGTH_SHORT).show(); return; }
            // Offline Smart AI fallback
            String[] parts = new String[]{"1. Plan: " + t, "2. Break into small steps", "3. Do first step in 10 mins", "4. Review and finish"};
            for (String p : parts) { tasks.add(0, p); saveToCloud(p); }
            saveToPhone(); refresh("");
            Toast.makeText(this, "AI Breakdown Added (Offline Smart AI)", Toast.LENGTH_SHORT).show();
        });

        btnSummary.setOnClickListener(v -> {
            int done = 0;
            for (String t : tasks) if (t.startsWith("✓ ")) done++;
            Toast.makeText(this, "Total: " + tasks.size() + " | Done: " + done + " | Todo: " + (tasks.size()-done), Toast.LENGTH_LONG).show();
        });

        btnShare.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, "My Tasks from TaskFlow AI:\n" + TextUtils.join("\n", tasks));
            startActivity(Intent.createChooser(i, "Share Tasks"));
        });

        btnClearDone.setOnClickListener(v -> {
            ArrayList<String> keep = new ArrayList<>();
            for (String t : tasks) if (!t.startsWith("✓ ")) keep.add(t);
            tasks.clear(); tasks.addAll(keep);
            saveToPhone(); refresh("");
            Toast.makeText(this, "Cleared Done", Toast.LENGTH_SHORT).show();
        });

        btnPomodoro.setOnClickListener(v -> {
            timerRunning = !timerRunning;
            Toast.makeText(this, timerRunning ? "Pomodoro Started - 25 mins focus!" : "Pomodoro Paused", Toast.LENGTH_SHORT).show();
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void onTextChanged(CharSequence s,int a,int b,int c){ refresh(s.toString()); }
            @Override public void afterTextChanged(Editable s){}
        });

        listView.setOnItemClickListener((p,v,pos,id) -> {
            String item = shown.get(pos);
            int idx = tasks.indexOf(item);
            if (idx >= 0) {
                if (item.startsWith("✓ ")) tasks.set(idx, item.substring(2));
                else tasks.set(idx, "✓ " + item);
                saveToPhone(); refresh(etSearch.getText().toString());
            }
        });

        listView.setOnItemLongClickListener((p,v,pos,id) -> {
            String item = shown.get(pos);
            tasks.remove(item); saveToPhone(); refresh(""); return true;
        });
    }

    void refresh(String query) {
        shown.clear();
        int done = 0;
        for (String t : tasks) {
            if (t.startsWith("✓ ")) done++;
            if (!query.isEmpty() && !t.toLowerCase().contains(query.toLowerCase())) continue;
            String filter = spinnerFilter != null ? spinnerFilter.getSelectedItem().toString() : "Filter: All";
            if (filter.contains("Done") && !t.startsWith("✓ ")) continue;
            if (filter.contains("Todo") && t.startsWith("✓ ")) continue;
            shown.add(t);
        }
        if (spinnerSort != null && spinnerSort.getSelectedItem().toString().contains("A-Z")) Collections.sort(shown);
        adapter.notifyDataSetChanged();
        int total = tasks.size();
        int pct = total == 0 ? 0 : (done * 100 / total);
        tvProgress.setText("Progress: " + pct + "%  •  " + done + " Done / " + total + " Total");
        progressBar.setProgress(pct);
        tvStreak.setText("🔥 Streak: " + done);
        // 3D bars weights
        setWeight(barTodo, Math.max(1, total - done));
        setWeight(barDone, Math.max(1, done));
        setWeight(barHigh, Math.max(1, countHigh()));
    }

    int countHigh() { int c=0; for(String t: tasks) if(t.contains("High")) c++; return c; }

    void setWeight(View v, int w) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.weight = w; v.setLayoutParams(lp);
    }

    void saveToPhone() {
        prefs.edit().putString("all_tasks", TextUtils.join("\n\n", tasks)).apply();
    }

    void saveToCloud(String title) {
        try {
            if (dbRef == null) return;
            HashMap<String,Object> m = new HashMap<>();
            m.put("title", title); m.put("done", false); m.put("time", System.currentTimeMillis());
            dbRef.push().setValue(m).addOnSuccessListener(a -> Toast.makeText(this, "Saved to Cloud + Phone", Toast.LENGTH_SHORT).show());
        } catch (Exception e) {}
    }
}
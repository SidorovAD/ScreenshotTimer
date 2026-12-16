package com.example.screenshottimer;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

class PendingStore {
    static final Object LOCK = new Object();
    private static final String FILE_NAME = "pending.json";

    static class Item {
        long id;
        String uri;
        long deleteAt;

        Item(long id, String uri, long deleteAt) {
            this.id = id;
            this.uri = uri;
            this.deleteAt = deleteAt;
        }
    }

    static List<Item> load(Context c) {
        synchronized (LOCK) {
            List<Item> items = new ArrayList<>();
            try {
                File f = new File(c.getFilesDir(), FILE_NAME);
                if (!f.exists()) return items;
                String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                JSONArray arr = new JSONArray(text);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    items.add(new Item(o.getLong("id"), o.getString("uri"), o.getLong("deleteAt")));
                }
            } catch (Exception ignored) {
            }
            return items;
        }
    }

    private static void save(Context c, List<Item> items) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("uri", it.uri);
                o.put("deleteAt", it.deleteAt);
                arr.put(o);
            }
            File f = new File(c.getFilesDir(), FILE_NAME);
            Files.write(f.toPath(), arr.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    static void add(Context c, Item item) {
        synchronized (LOCK) {
            List<Item> items = load(c);
            items.add(item);
            save(c, items);
        }
    }

    static List<Item> takeDue(Context c, long now) {
        synchronized (LOCK) {
            List<Item> items = load(c);
            List<Item> due = new ArrayList<>();
            for (Item it : items) {
                if (it.deleteAt <= now) due.add(it);
            }
            items.removeAll(due);
            save(c, items);
            return due;
        }
    }

    static int count(Context c) {
        synchronized (LOCK) {
            return load(c).size();
        }
    }
}

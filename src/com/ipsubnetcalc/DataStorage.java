package com.ipsubnetcalc;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.List;

public class DataStorage {
    private static final String FILE_NAME = "subnet_data.json";
    private static final Gson gson = new Gson();

    // Save list of data (for example: table rows or subnet results)
    public static void saveData(List<String> data) {
        try (FileWriter writer = new FileWriter(FILE_NAME)) {
            gson.toJson(data, writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // Load data back into the program
    public static List<String> loadData() {
        try (FileReader reader = new FileReader(FILE_NAME)) {
            Type type = new TypeToken<List<String>>() {}.getType();
            return gson.fromJson(reader, type);
        } catch (IOException e) {
            // File doesn’t exist yet → return empty
            return new java.util.ArrayList<>();
        }
    }
}

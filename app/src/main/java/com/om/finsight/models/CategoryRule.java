package com.om.finsight.models;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Represents a user-defined or custom spending/income category with optional SMS keywords.
 */
public class CategoryRule {

    private long id;
    private String name;
    private String type;
    private String keywords;

    public CategoryRule() {
        this.id = -1;
        this.type = Transaction.TYPE_EXPENSE;
    }

    public CategoryRule(String name, String type, String keywords) {
        this.id = -1;
        this.name = name != null ? name.trim() : "";
        this.type = type != null ? type : Transaction.TYPE_EXPENSE;
        this.keywords = keywords != null ? keywords.trim() : "";
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name != null ? name.trim() : "";
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getKeywords() {
        return keywords;
    }

    public void setKeywords(String keywords) {
        this.keywords = keywords != null ? keywords.trim() : "";
    }

    public List<String> getKeywordList() {
        List<String> list = new ArrayList<>();
        if (keywords == null || keywords.trim().isEmpty()) {
            return list;
        }
        String[] parts = keywords.split(",");
        for (String part : parts) {
            String trimmed = part.trim().toLowerCase(Locale.US);
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    public boolean matchesText(String lowerText) {
        if (lowerText == null || lowerText.isEmpty()) {
            return false;
        }
        for (String kw : getKeywordList()) {
            if (lowerText.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}

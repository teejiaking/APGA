package com.beginsecure.ap_ga.model;

/**
 * Represents a FAQ entry, persisted as a CSV row in faq.csv.
 * CSV format: id,question,answer
 */
public class FAQ {

    private String id;
    private String question;
    private String answer;

    public FAQ() {}

    public FAQ(String id, String question, String answer) {
        this.id       = id;
        this.question = question;
        this.answer   = answer;
    }

    public String toCsvRow() {
        return String.join("|", escapeBar(id), escapeBar(question), escapeBar(answer));
    }

    public static FAQ fromCsvRow(String row) {
        String[] p = row.split("\\|", -1);
        if (p.length < 3) throw new IllegalArgumentException("Invalid FAQ row: " + row);
        return new FAQ(p[0], p[1], p[2]);
    }

    /** Use pipe delimiter so commas can appear freely in question/answer text. */
    private static String escapeBar(String s) {
        return s == null ? "" : s.replace("|", "/");
    }

    public String getId()             { return id; }
    public void setId(String v)       { id = v; }

    public String getQuestion()       { return question; }
    public void setQuestion(String v) { question = v; }

    public String getAnswer()         { return answer; }
    public void setAnswer(String v)   { answer = v; }
}

package com.edu.aianalysis.module.internship.util;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

import java.util.List;
import java.util.Map;

public final class WordTemplateUtils {

    private WordTemplateUtils() {
    }

    public static void replaceAll(XWPFDocument document, Map<String, String> replacements) {
        for (XWPFParagraph paragraph : document.getParagraphs()) {
            replaceInParagraph(paragraph, replacements);
        }
        for (XWPFTable table : document.getTables()) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    for (XWPFParagraph paragraph : cell.getParagraphs()) {
                        replaceInParagraph(paragraph, replacements);
                    }
                }
            }
        }
    }

    public static void replaceInParagraph(XWPFParagraph paragraph, Map<String, String> replacements) {
        String text = paragraph.getText();
        if (text == null || text.isEmpty()) {
            return;
        }
        String replaced = text;
        for (Map.Entry<String, String> entry : replacements.entrySet()) {
            if (replaced.contains(entry.getKey())) {
                replaced = replaced.replace(entry.getKey(), entry.getValue());
            }
        }
        if (replaced.equals(text)) {
            return;
        }
        clearRuns(paragraph);
        XWPFRun run = paragraph.createRun();
        run.setText(replaced);
        run.setFontSize(12);
    }

    public static void setCellText(XWPFTableCell cell, String text) {
        XWPFParagraph paragraph = cell.getParagraphs().isEmpty()
                ? cell.addParagraph()
                : cell.getParagraphs().get(0);
        clearRuns(paragraph);
        XWPFRun run = paragraph.createRun();
        run.setText(text == null ? "" : text);
        run.setFontSize(12);
    }

    public static void fillTableRows(XWPFTable table, int dataStartRow, List<String[]> rows) {
        while (table.getRows().size() > dataStartRow) {
            table.removeRow(dataStartRow);
        }
        int columnCount = table.getRow(0).getTableCells().size();
        for (String[] values : rows) {
            XWPFTableRow row = table.createRow();
            ensureCells(row, columnCount);
            for (int i = 0; i < values.length && i < columnCount; i++) {
                setCellText(row.getCell(i), values[i]);
            }
        }
    }

    private static void ensureCells(XWPFTableRow row, int count) {
        while (row.getTableCells().size() < count) {
            row.addNewTableCell();
        }
    }

    private static void clearRuns(XWPFParagraph paragraph) {
        for (int i = paragraph.getRuns().size() - 1; i >= 0; i--) {
            paragraph.removeRun(i);
        }
    }
}

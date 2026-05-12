package com.devtools.csvturn;

public record CsvTurnRequest(
        String inputText,
        InputFormat inputFormat,
        OutputFormat outputFormat,
        Boolean transpose,
        Boolean hasHeaderRow,
        Character quoteChar,
        Character delimiterChar,
        IrregularColumnPolicy irregularColumnPolicy,
        Integer maxInputBytes,
        Integer maxCellBytes,
        Integer maxRows,
        Integer maxColumns
) {

    public CsvTurnRequest(String inputText, InputFormat inputFormat, OutputFormat outputFormat) {
        this(inputText, inputFormat, outputFormat, false, true, null, null, null, null, null, null, null);
    }

    public CsvTurnRequest(String inputText) {
        this(inputText, InputFormat.CSV, OutputFormat.MARKDOWN_TABLE, false, true, null, null, null, null, null, null, null);
    }
}

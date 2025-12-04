package com.safepathjdbc.etl;

public class EtlResult {
    private int totalRows;
    private int insertedRows;
    private int invalidRows;
    private int duplicateRows;

    public EtlResult(int totalRows, int insertedRows, int invalidRows) {
        this(totalRows, insertedRows, invalidRows, 0);
    }

    public EtlResult(int totalRows, int insertedRows, int invalidRows, int duplicateRows) {
        this.totalRows = totalRows;
        this.insertedRows = insertedRows;
        this.invalidRows = invalidRows;
        this.duplicateRows = duplicateRows;
    }

    public int getTotalRows() { return totalRows; }
    public void setTotalRows(int totalRows) { this.totalRows = totalRows; }

    public int getInsertedRows() { return insertedRows; }
    public void setInsertedRows(int insertedRows) { this.insertedRows = insertedRows; }

    public int getInvalidRows() { return invalidRows; }
    public void setInvalidRows(int invalidRows) { this.invalidRows = invalidRows; }

    public int getDuplicateRows() { return duplicateRows; }
    public void setDuplicateRows(int duplicateRows) { this.duplicateRows = duplicateRows; }
}
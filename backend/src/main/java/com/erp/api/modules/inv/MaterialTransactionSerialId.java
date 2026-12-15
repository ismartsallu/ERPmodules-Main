package com.erp.api.modules.inv;

import java.io.Serializable;
import java.util.Objects;

public class MaterialTransactionSerialId implements Serializable {
    private long transactionId;
    private String serial = "";

    public MaterialTransactionSerialId() {}
    public MaterialTransactionSerialId(long transactionId, String serial) {
        this.transactionId = transactionId;
        this.serial = serial;
    }

    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MaterialTransactionSerialId that)) return false;
        return transactionId == that.transactionId && Objects.equals(serial, that.serial);
    }

    @Override
    public int hashCode() { return Objects.hash(transactionId, serial); }
}

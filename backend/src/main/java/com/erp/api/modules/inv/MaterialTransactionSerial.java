package com.erp.api.modules.inv;

import jakarta.persistence.*;

@Entity
@Table(name = "inv_material_transaction_serials")
@IdClass(MaterialTransactionSerialId.class)
public class MaterialTransactionSerial {
    @Id
    @Column(name = "transaction_id", nullable = false)
    private long transactionId;

    @Id
    @Column(name = "serial_no", nullable = false, length = 80)
    private String serial = "";

    public MaterialTransactionSerial() {}
    public MaterialTransactionSerial(long transactionId, String serial) {
        this.transactionId = transactionId;
        this.serial = serial;
    }

    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }
}

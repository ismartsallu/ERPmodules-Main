package com.erp.api.modules.org;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "org_currencies")
public class Currency {
    @Id
    @Column(length = 3)
    private String code = "";

    @Column(nullable = false, length = 50)
    private String name = "";

    @Column(nullable = false, length = 5)
    private String symbol = "";

    @Column(name = "decimal_precision", nullable = false)
    @JsonProperty("precision")
    private int precision = 2;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSymbol() { return symbol; }
    public void setSymbol(String symbol) { this.symbol = symbol; }
    @JsonProperty("precision")
    public int getPrecision() { return precision; }
    public void setPrecision(int precision) { this.precision = precision; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}

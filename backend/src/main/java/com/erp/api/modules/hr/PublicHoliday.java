package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "hr_public_holidays", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_holiday_date", columnNames = "holiday_date")
})
public class PublicHoliday extends AuditableEntity {
    @Column(name = "holiday_date", nullable = false)
    @JsonProperty("date")
    private LocalDate date;

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "name_ar", length = 100)
    private String nameAr;

    @JsonProperty("date")
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
}

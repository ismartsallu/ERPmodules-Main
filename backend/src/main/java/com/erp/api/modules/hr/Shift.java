package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;

@Entity
@Table(name = "hr_shifts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_shifts_code", columnNames = "code")
})
public class Shift extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime = LocalTime.of(8, 0);

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime = LocalTime.of(17, 0);

    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes;

    @Column(name = "grace_minutes", nullable = false)
    private int graceMinutes = 15;

    @JsonIgnore
    @Column(name = "weekly_off_days", nullable = false, length = 30)
    private String weeklyOffDaysCsv = "5,6";

    @Column(name = "differential_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal differentialPercent = BigDecimal.ZERO;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }
    public int getBreakMinutes() { return breakMinutes; }
    public void setBreakMinutes(int breakMinutes) { this.breakMinutes = breakMinutes; }
    public int getGraceMinutes() { return graceMinutes; }
    public void setGraceMinutes(int graceMinutes) { this.graceMinutes = graceMinutes; }
    public String getWeeklyOffDaysCsv() { return weeklyOffDaysCsv; }
    public void setWeeklyOffDaysCsv(String weeklyOffDaysCsv) { this.weeklyOffDaysCsv = weeklyOffDaysCsv; }

    @Transient
    @JsonProperty("weeklyOffDays")
    public List<Integer> getWeeklyOffDays() {
        List<Integer> out = new ArrayList<>();
        if (weeklyOffDaysCsv == null || weeklyOffDaysCsv.isBlank()) return out;
        for (String p : weeklyOffDaysCsv.split(",")) {
            try { out.add(Integer.parseInt(p.trim())); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    @Transient
    @JsonProperty("weeklyOffDays")
    public void setWeeklyOffDays(List<Integer> days) {
        if (days == null || days.isEmpty()) {
            this.weeklyOffDaysCsv = "5,6";
            return;
        }
        this.weeklyOffDaysCsv = String.join(",", days.stream().map(String::valueOf).toList());
    }

    public BigDecimal getDifferentialPercent() { return differentialPercent; }
    public void setDifferentialPercent(BigDecimal differentialPercent) { this.differentialPercent = differentialPercent; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}

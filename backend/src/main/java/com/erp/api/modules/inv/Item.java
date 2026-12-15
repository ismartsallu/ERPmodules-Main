package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.StringListConverter;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "inv_items", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_items_code", columnNames = "code"),
        @UniqueConstraint(name = "uk_inv_items_barcode", columnNames = "barcode")
})
public class Item extends AuditableEntity {
    @Column(nullable = false, length = 40)
    private String code = "";

    @Convert(converter = StringListConverter.class)
    @Column(nullable = false, columnDefinition = "TEXT")
    private List<String> segments = new ArrayList<>();

    @Column(nullable = false, length = 240)
    private String description = "";

    @Column(name = "long_description", length = 4000)
    private String longDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_type", nullable = false, length = 20)
    private ItemType itemType = ItemType.Inventory;

    @Column(name = "status_code", nullable = false, length = 20)
    private String statusCode = "ACTIVE";

    @Column(name = "primary_uom_id", nullable = false)
    private long primaryUomId;

    @Column(name = "purchasing_uom_id")
    private Long purchasingUomId;

    @Column(nullable = false)
    private boolean stockable = true;

    @Column(nullable = false)
    private boolean purchasable = true;

    @Column(name = "customer_orderable", nullable = false)
    private boolean customerOrderable = true;

    @Column(nullable = false)
    private boolean transactable = true;

    @Column(name = "unit_weight", precision = 18, scale = 4)
    private BigDecimal unitWeight;

    @Column(name = "weight_uom", length = 10)
    private String weightUom;

    @Column(precision = 18, scale = 4)
    private BigDecimal length;

    @Column(precision = 18, scale = 4)
    private BigDecimal width;

    @Column(precision = 18, scale = 4)
    private BigDecimal height;

    @Column(name = "unit_volume", precision = 18, scale = 4)
    private BigDecimal unitVolume;

    @Column(name = "dimension_uom", length = 10)
    private String dimensionUom;

    @Column(name = "country_of_origin", length = 2)
    private String countryOfOrigin;

    @Column(length = 60)
    private String barcode;

    @Column(name = "supplier_barcode", length = 60)
    private String supplierBarcode;

    @Column(name = "is_template", nullable = false)
    @JsonProperty("isTemplate")
    private boolean isTemplate;

    @Column(name = "template_id")
    private Long templateId;

    @Column(name = "variant_attributes", length = 200)
    private String variantAttributes;

    @Column(name = "tax_code", length = 30)
    private String taxCode;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public List<String> getSegments() { return segments; }
    public void setSegments(List<String> segments) { this.segments = segments; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLongDescription() { return longDescription; }
    public void setLongDescription(String longDescription) { this.longDescription = longDescription; }
    public ItemType getItemType() { return itemType; }
    public void setItemType(ItemType itemType) { this.itemType = itemType; }
    public String getStatusCode() { return statusCode; }
    public void setStatusCode(String statusCode) { this.statusCode = statusCode; }
    public long getPrimaryUomId() { return primaryUomId; }
    public void setPrimaryUomId(long primaryUomId) { this.primaryUomId = primaryUomId; }
    public Long getPurchasingUomId() { return purchasingUomId; }
    public void setPurchasingUomId(Long purchasingUomId) { this.purchasingUomId = purchasingUomId; }
    public boolean isStockable() { return stockable; }
    public void setStockable(boolean stockable) { this.stockable = stockable; }
    public boolean isPurchasable() { return purchasable; }
    public void setPurchasable(boolean purchasable) { this.purchasable = purchasable; }
    public boolean isCustomerOrderable() { return customerOrderable; }
    public void setCustomerOrderable(boolean customerOrderable) { this.customerOrderable = customerOrderable; }
    public boolean isTransactable() { return transactable; }
    public void setTransactable(boolean transactable) { this.transactable = transactable; }
    public BigDecimal getUnitWeight() { return unitWeight; }
    public void setUnitWeight(BigDecimal unitWeight) { this.unitWeight = unitWeight; }
    public String getWeightUom() { return weightUom; }
    public void setWeightUom(String weightUom) { this.weightUom = weightUom; }
    public BigDecimal getLength() { return length; }
    public void setLength(BigDecimal length) { this.length = length; }
    public BigDecimal getWidth() { return width; }
    public void setWidth(BigDecimal width) { this.width = width; }
    public BigDecimal getHeight() { return height; }
    public void setHeight(BigDecimal height) { this.height = height; }
    public BigDecimal getUnitVolume() { return unitVolume; }
    public void setUnitVolume(BigDecimal unitVolume) { this.unitVolume = unitVolume; }
    public String getDimensionUom() { return dimensionUom; }
    public void setDimensionUom(String dimensionUom) { this.dimensionUom = dimensionUom; }
    public String getCountryOfOrigin() { return countryOfOrigin; }
    public void setCountryOfOrigin(String countryOfOrigin) { this.countryOfOrigin = countryOfOrigin; }
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode; }
    public String getSupplierBarcode() { return supplierBarcode; }
    public void setSupplierBarcode(String supplierBarcode) { this.supplierBarcode = supplierBarcode; }
    @JsonProperty("isTemplate")
    public boolean isTemplate() { return isTemplate; }
    public void setTemplate(boolean template) { isTemplate = template; }
    public Long getTemplateId() { return templateId; }
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    public String getVariantAttributes() { return variantAttributes; }
    public void setVariantAttributes(String variantAttributes) { this.variantAttributes = variantAttributes; }
    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }
}

package com.erp.api.modules.zatca;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ZatcaDemoStep implements DemoStep {
    private final ZatcaSetupRepository setups;
    private final ZatcaDeviceRepository devices;

    public ZatcaDemoStep(ZatcaSetupRepository setups, ZatcaDeviceRepository devices) {
        this.setups = setups;
        this.devices = devices;
    }

    @Override
    public int order() {
        return 260;
    }

    @Override
    public void run(DemoContext c) {
        if (c.legalEntityId == 0 || setups.existsByLegalEntityId(c.legalEntityId)) return;

        ZatcaSetup s = new ZatcaSetup();
        s.setLegalEntityId(c.legalEntityId);
        s.setSellerNameAr("شركة النور للتجارة");
        s.setStreetName("King Fahd Road");
        s.setBuildingNumber("8228");
        s.setAdditionalNumber("2121");
        s.setDistrict("Al Olaya");
        s.setCity("Riyadh");
        s.setPostalCode("12214");
        s.setRegion("Riyadh");
        s.setBusinessCategory("Wholesale and retail trade");
        s.setEnvironment(ZatcaEnvironment.Sandbox);
        s.setEnabled(false);
        setups.save(s);

        Long ou = c.operatingUnits.get("ANT-RUH");
        ZatcaDevice d = new ZatcaDevice();
        d.setLegalEntityId(c.legalEntityId);
        d.setOperatingUnitId(ou == null || ou == 0 ? null : ou);
        d.setName("Riyadh EGS-1");
        d.setCommonName("TST-ANT-RUH-EGS1");
        d.setOrganizationUnit("Riyadh Branch");
        d.setInvoiceTypes("1100");
        d.setSerialNumber("1-NBS|2-ERP|3-" + UUID.randomUUID());
        d.setStatus(ZatcaDeviceStatus.New);
        devices.save(d);
    }
}

package finalproject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/** Pharmacist: dispense prescriptions + manage stock. */
public class PharmacyPanel extends TabbedPane {

    public PharmacyPanel(AppContext ctx) {
        addTab("Prescriptions", new PrescriptionsPane(ctx));
        addTab("Medication inventory", new InventoryPane(ctx));
    }

    /** One prescription together with the consultation and record that own it. */
    static class Rx {
        final MedicalRecord record;
        final Consultation consultation;
        final Prescription prescription;

        Rx(MedicalRecord record, Consultation consultation) {
            this.record = record;
            this.consultation = consultation;
            this.prescription = consultation.getPrescription();
        }
    }

    static class PrescriptionsPane extends BasePane {
        private final AppContext ctx;
        private final TableView<Rx> rxTable = UiUtil.table();
        private final TableView<PrescriptionItem> itemTable = UiUtil.table();
        private final CheckBox showDone = new CheckBox("Show fully dispensed");

        PrescriptionsPane(AppContext ctx) {
            this.ctx = ctx;
            rxTable.getColumns().add(UiUtil.<Rx>col("Prescription", r -> r.prescription.getPrescriptionId(), 100));
            rxTable.getColumns().add(UiUtil.<Rx>col("Patient", r -> ctx.patientName(r.consultation.getPatientId()), 160));
            rxTable.getColumns().add(UiUtil.<Rx>col("Issued", r -> r.prescription.getIssuedAt().format(UiUtil.DATE_TIME), 130));
            rxTable.getColumns().add(UiUtil.<Rx>col("Items", r -> String.valueOf(r.prescription.getItems().size()), 50));
            rxTable.getColumns().add(UiUtil.<Rx>col("Status", r -> statusOf(r.prescription).name(), 130));
            rxTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> showItems(b));

            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Medication", i -> i.getMedication().getName(), 160));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Dosage", PrescriptionItem::getDosage, 80));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Frequency", PrescriptionItem::getFrequency, 90));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Days", i -> String.valueOf(i.getDurationDays()), 50));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Prescribed", i -> String.valueOf(i.getQuantity()), 80));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Dispensed", i -> String.valueOf(i.getDispensedQty()), 80));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Remaining", i -> String.valueOf(i.remainingQty()), 80));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("In stock", i -> String.valueOf(stockOf(i)), 70));
            itemTable.getColumns().add(UiUtil.<PrescriptionItem>col("Instructions", PrescriptionItem::getInstructions, 200));

            showDone.selectedProperty().addListener((o, a, b) -> refresh());
            getChildren().addAll(UiUtil.title("Prescriptions"),
                    UiUtil.bar(showDone, UiUtil.button("Refresh", this::refresh)),
                    rxTable, new Label("Items of the selected prescription"), itemTable,
                    UiUtil.bar(UiUtil.primary("Dispense selected item", this::dispenseSelected),
                            UiUtil.primary("Dispense everything available", this::dispenseAll)));
            refresh();
        }

        /** Prescription has no status setter, so the status is derived from what was dispensed. */
        static PrescriptionStatus statusOf(Prescription p) {
            if (p.getStatus() == PrescriptionStatus.REJECTED) {
                return PrescriptionStatus.REJECTED;
            }
            if (p.isFullyDispensed()) {
                return PrescriptionStatus.DISPENSED;
            }
            for (PrescriptionItem i : p.getItems()) {
                if (i.getDispensedQty() > 0) {
                    return PrescriptionStatus.PARTIALLY_DISPENSED;
                }
            }
            return PrescriptionStatus.PENDING;
        }

        private int stockOf(PrescriptionItem i) {
            return ctx.medications.findById(i.getMedication().getMedicationId())
                    .map(Medication::getStockQty).orElse(0);
        }

        @Override
        public void refresh() {
            Rx keep = rxTable.getSelectionModel().getSelectedItem();
            List<Rx> list = new ArrayList<>();
            for (MedicalRecord r : ctx.records.findAll()) {
                for (Consultation c : r.getHistory()) {
                    if (c.isCompleted() && c.getPrescription() != null) {
                        Rx rx = new Rx(r, c);
                        if (showDone.isSelected() || statusOf(rx.prescription) != PrescriptionStatus.DISPENSED) {
                            list.add(rx);
                        }
                    }
                }
            }
            list.sort(Comparator.comparing((Rx r) -> r.prescription.getIssuedAt()));
            rxTable.getItems().setAll(list);
            if (keep != null) {
                for (Rx r : list) {
                    if (r.prescription.getPrescriptionId().equals(keep.prescription.getPrescriptionId())) {
                        rxTable.getSelectionModel().select(r);
                    }
                }
            }
            showItems(rxTable.getSelectionModel().getSelectedItem());
        }

        private void showItems(Rx rx) {
            itemTable.getItems().setAll(rx == null ? new ArrayList<>() : rx.prescription.getItems());
            itemTable.refresh();
        }

        private Rx selectedRx() {
            Rx rx = rxTable.getSelectionModel().getSelectedItem();
            if (rx == null) {
                throw new IllegalStateException("Select a prescription first.");
            }
            return rx;
        }

        private void dispenseSelected() {
            Rx rx = selectedRx();
            PrescriptionItem item = itemTable.getSelectionModel().getSelectedItem();
            if (item == null) {
                throw new IllegalStateException("Select a medication item first.");
            }
            if (item.remainingQty() <= 0) {
                throw new IllegalStateException("This item is already fully dispensed.");
            }
            TextField qty = new TextField(String.valueOf(Math.max(1, Math.min(item.remainingQty(), stockOf(item)))));
            UiUtil.formDialog("Dispense " + item.getMedication().getName(),
                    UiUtil.form("Remaining to dispense", new Label(String.valueOf(item.remainingQty())),
                            "In stock", new Label(String.valueOf(stockOf(item))),
                            "Quantity now", qty),
                    () -> dispense(rx, item, UiUtil.integer("Quantity", qty.getText(), 1)));
            refresh();
        }

        private void dispenseAll() {
            Rx rx = selectedRx();
            int done = 0;
            for (PrescriptionItem item : rx.prescription.getItems()) {
                int qty = Math.min(item.remainingQty(), stockOf(item));
                if (qty > 0) {
                    dispense(rx, item, qty);
                    done++;
                }
            }
            refresh();
            if (done == 0) {
                UiUtil.info("Nothing could be dispensed (already dispensed or out of stock).");
            }
        }

        private void dispense(Rx rx, PrescriptionItem item, int qty) {
            // always use the repository's current medication (it is replaced when restocked)
            Medication med = ctx.medications.findById(item.getMedication().getMedicationId()).orElseThrow(
                    () -> new IllegalStateException("Medication no longer exists."));
            if (qty > item.remainingQty()) {
                throw new IllegalArgumentException("Cannot dispense more than the remaining " + item.remainingQty() + ".");
            }
            if (!med.hasStock(qty)) {
                throw new InsufficientStockException(med, qty);
            }
            med.deduct(qty);
            item.restoreDispensedQty(item.getDispensedQty() + qty);
            ctx.medications.save(med);
            ctx.records.save(rx.record);
            ctx.bus.publish(new MedicationDispensed(rx.prescription.getPrescriptionId(), med, qty));
            if (med.isLowStock()) {
                ctx.bus.publish(new StockLow(med));
            }
        }
    }
}

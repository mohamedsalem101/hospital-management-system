package finalproject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Accountant: create invoices (Builder + Decorator) and record payments. */
public class BillingPanel extends TabbedPane {

    private static final String REF = "Ref ";

    public BillingPanel(AppContext ctx) {
        addTab("New invoice", new NewInvoicePane(ctx));
        addTab("Invoices & payments", new InvoicesPane(ctx));
    }

    // ===================== new invoice =====================
    static class NewInvoicePane extends BasePane {
        private final AppContext ctx;
        private final ComboBox<Patient> patient;
        private final ComboBox<Consultation> consultation = new ComboBox<>();
        private final TextField extra = new TextField("0"), discount = new TextField("0");
        private final TextArea preview = new TextArea();

        NewInvoicePane(AppContext ctx) {
            this.ctx = ctx;
            patient = UiUtil.combo(ctx.patients.findAll(), p -> p.getName() + " (" + p.getPatientId() + ")");
            consultation.setPrefWidth(300);
            consultation.setConverter(new javafx.util.StringConverter<Consultation>() {
                @Override
                public String toString(Consultation c) {
                    return c == null ? "" : c.getStartedAt().format(UiUtil.DATE_TIME) + " - " + c.getDiagnosis();
                }

                @Override
                public Consultation fromString(String s) {
                    return null;
                }
            });
            preview.setEditable(false);
            preview.setPrefRowCount(12);

            patient.valueProperty().addListener((o, a, b) -> loadConsultations());
            consultation.valueProperty().addListener((o, a, b) -> updatePreview());
            extra.textProperty().addListener((o, a, b) -> updatePreview());
            discount.textProperty().addListener((o, a, b) -> updatePreview());

            VBox form = UiUtil.card(
                    UiUtil.form("Patient", patient, "Completed consultation", consultation,
                            "Additional service fee (EGP)", extra, "Discount (%)", discount),
                    UiUtil.bar(UiUtil.primary("Create invoice", this::create)));
            VBox prev = UiUtil.card(new Label("Charge preview"), preview);
            HBox row = new HBox(12, form, prev);
            HBox.setHgrow(prev, Priority.ALWAYS);
            getChildren().addAll(UiUtil.title("Create invoice"),
                    UiUtil.subtitle("Only completed consultations that were not invoiced yet are listed."), row);
            refresh();
        }

        @Override
        public void refresh() {
            Patient keep = patient.getValue();
            patient.getItems().setAll(ctx.patients.findAll());
            if (keep != null) {
                for (Patient p : patient.getItems()) {
                    if (p.getPatientId().equals(keep.getPatientId())) {
                        patient.setValue(p);
                    }
                }
            }
            loadConsultations();
        }

        private Set<String> invoicedConsultations() {
            Set<String> refs = new HashSet<>();
            for (Invoice inv : ctx.invoices.findAll()) {
                for (InvoiceItem item : inv.getItems()) {
                    if (item.getDescription().startsWith(REF)) {
                        refs.add(item.getDescription().substring(REF.length()));
                    }
                }
            }
            return refs;
        }

        private void loadConsultations() {
            consultation.getItems().clear();
            Patient p = patient.getValue();
            if (p != null) {
                Set<String> done = invoicedConsultations();
                for (MedicalRecord r : ctx.records.findAll()) {
                    if (r.getPatientId().equals(p.getPatientId())) {
                        for (Consultation c : r.getCompletedHistory()) {
                            if (!done.contains(c.getConsultationId())) {
                                consultation.getItems().add(c);
                            }
                        }
                    }
                }
                if (!consultation.getItems().isEmpty()) {
                    consultation.getSelectionModel().selectFirst();
                }
            }
            updatePreview();
        }

        private double fee(Consultation c) {
            return ctx.doctors.findById(c.getDoctorId()).map(Doctor::getConsultationFee).orElse(0.0);
        }

        private double medCost(Consultation c) {
            double total = 0;
            if (c.getPrescription() != null) {
                for (PrescriptionItem i : c.getPrescription().getItems()) {
                    total += i.getQuantity() * i.getMedication().getUnitPrice();
                }
            }
            return total;
        }

        private ChargeCalculator calculator(Consultation c, double extraFee, double pct) {
            ChargeCalculator calc = new BaseChargeCalculator(fee(c), medCost(c));
            if (extraFee > 0) {
                calc = new AdditionalServiceDecorator(calc, extraFee);
            }
            if (pct > 0) {
                calc = new DiscountDecorator(calc, pct);
            }
            return calc;
        }

        private double extraValue() {
            return extra.getText().trim().isEmpty() ? 0 : UiUtil.number("Additional service fee", extra.getText(), 0);
        }

        private double pctValue() {
            double pct = discount.getText().trim().isEmpty() ? 0 : UiUtil.number("Discount", discount.getText(), 0);
            if (pct > 100) {
                throw new ValidationException("Discount", "Discount cannot be more than 100%.");
            }
            return pct;
        }

        private void updatePreview() {
            Consultation c = consultation.getValue();
            if (c == null) {
                preview.setText("Select a patient and a completed consultation.");
                return;
            }
            try {
                ChargeCalculator calc = calculator(c, extraValue(), pctValue());
                preview.setText("Consultation fee : EGP " + UiUtil.money(fee(c))
                        + "\nMedications      : EGP " + UiUtil.money(medCost(c))
                        + "\n\nCalculation: " + calc.describe()
                        + "\n\nTOTAL: EGP " + UiUtil.money(UiUtil.round2(calc.calculate())));
            } catch (RuntimeException e) {
                preview.setText(UiUtil.messageOf(e));
            }
        }

        private void create() {
            Patient p = patient.getValue();
            Consultation c = consultation.getValue();
            if (p == null || c == null) {
                throw new IllegalStateException("Select a patient and a consultation to invoice.");
            }
            double extraFee = extraValue();
            double pct = pctValue();

            InvoiceBuilder builder = new InvoiceBuilder().forPatient(p).addConsultationFee(fee(c));
            if (c.getPrescription() != null) {
                for (PrescriptionItem i : c.getPrescription().getItems()) {
                    builder.addMedication(i.getMedication(), i.getQuantity());
                }
            }
            Invoice invoice = builder.build();
            if (extraFee > 0) {
                invoice.addItem(new InvoiceItem("Additional service", 1, extraFee));
            }
            // zero-priced marker line: remembers which consultation this invoice belongs to
            invoice.addItem(new InvoiceItem(REF + c.getConsultationId(), 1, 0));
            invoice.setDiscount(UiUtil.round2(invoice.getSubtotal() * pct / 100.0));
            invoice.calculateTotal();
            ctx.invoices.save(invoice);

            UiUtil.info("Invoice created. Total: EGP " + UiUtil.money(invoice.getTotalAmount()));
            extra.setText("0");
            discount.setText("0");
            loadConsultations();
        }
    }

    // ===================== invoices =====================
    static class InvoicesPane extends BasePane {
        private final AppContext ctx;
        private final TableView<Invoice> table = UiUtil.table();
        private final TextField search = new TextField();

        InvoicesPane(AppContext ctx) {
            this.ctx = ctx;
            table.getColumns().add(UiUtil.<Invoice>col("Invoice", i -> i.getInvoiceId().substring(0, 8), 90));
            table.getColumns().add(UiUtil.<Invoice>col("Patient", i -> i.getPatient().getName(), 160));
            table.getColumns().add(UiUtil.<Invoice>col("Issued", i -> i.getIssuedAt().format(UiUtil.DATE_TIME), 130));
            table.getColumns().add(UiUtil.<Invoice>col("Total", i -> UiUtil.money(i.getTotalAmount()), 80));
            table.getColumns().add(UiUtil.<Invoice>col("Paid", i -> UiUtil.money(i.getPaidAmount()), 80));
            table.getColumns().add(UiUtil.<Invoice>col("Balance", i -> UiUtil.money(i.getBalance()), 80));
            table.getColumns().add(UiUtil.<Invoice>col("Status", i -> i.getStatus().name(), 110));

            search.setPromptText("Search by patient name...");
            search.setPrefWidth(250);
            search.textProperty().addListener((o, a, b) -> refresh());
            getChildren().addAll(UiUtil.title("Invoices & payments"),
                    UiUtil.bar(search, UiUtil.button("Refresh", this::refresh)),
                    table,
                    UiUtil.bar(UiUtil.primary("Record payment", this::pay),
                            UiUtil.button("View details", this::details)));
            refresh();
        }

        @Override
        public void refresh() {
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase();
            List<Invoice> list = new ArrayList<>();
            for (Invoice i : ctx.invoices.findAll()) {
                if (q.isEmpty() || i.getPatient().getName().toLowerCase().contains(q)) {
                    list.add(i);
                }
            }
            list.sort(Comparator.comparing(Invoice::getIssuedAt).reversed());
            table.getItems().setAll(list);
            table.refresh();
        }

        private Invoice selected() {
            Invoice i = table.getSelectionModel().getSelectedItem();
            if (i == null) {
                throw new IllegalStateException("Select an invoice first.");
            }
            return i;
        }

        private void pay() {
            Invoice inv = selected();
            if (inv.getStatus() == InvoiceStatus.PAID || inv.getBalance() <= 0) {
                throw new IllegalStateException("This invoice is already fully paid.");
            }
            TextField amount = new TextField(UiUtil.money(inv.getBalance()));
            ComboBox<PaymentMethod> method = new ComboBox<>();
            method.getItems().addAll(PaymentMethod.values());
            method.getSelectionModel().select(PaymentMethod.CASH);
            UiUtil.formDialog("Record payment",
                    UiUtil.form("Balance due (EGP)", new Label(UiUtil.money(inv.getBalance())),
                            "Amount (EGP)", amount, "Method", method),
                    () -> {
                        double amt = UiUtil.round2(UiUtil.number("Amount", amount.getText(), 0.01));
                        // pay the exact balance when the user pays "everything"
                        if (Math.abs(amt - inv.getBalance()) < 0.005) {
                            amt = inv.getBalance();
                        }
                        inv.applyPayment(new Payment(ctx.newId("PAY-"), amt, method.getValue()));
                        ctx.invoices.save(inv);
                        ctx.bus.publish(new InvoicePaid(inv.getInvoiceId(), amt));
                    });
            refresh();
        }

        private void details() {
            Invoice inv = selected();
            StringBuilder sb = new StringBuilder();
            sb.append("Invoice  : ").append(inv.getInvoiceId()).append('\n');
            sb.append("Patient  : ").append(inv.getPatient().getName()).append('\n');
            sb.append("Issued   : ").append(inv.getIssuedAt().format(UiUtil.DATE_TIME)).append("\n\n");
            for (InvoiceItem i : inv.getItems()) {
                if (i.getDescription().startsWith(REF)) {
                    continue;
                }
                sb.append(String.format("%-28s %3d x %9s = %10s%n", i.getDescription(), i.getQuantity(),
                        UiUtil.money(i.getUnitPrice()), UiUtil.money(i.getLineTotal())));
            }
            sb.append("\nSubtotal : ").append(UiUtil.money(inv.getSubtotal()));
            sb.append("\nDiscount : ").append(UiUtil.money(inv.getDiscount()));
            sb.append("\nTotal    : ").append(UiUtil.money(inv.getTotalAmount()));
            sb.append("\nPaid     : ").append(UiUtil.money(inv.getPaidAmount()));
            sb.append("\nBalance  : ").append(UiUtil.money(inv.getBalance()));
            sb.append("\nStatus   : ").append(inv.getStatus()).append("\n\nPayments:\n");
            if (inv.getPayments().isEmpty()) {
                sb.append("  (none)\n");
            }
            for (Payment p : inv.getPayments()) {
                sb.append("  ").append(p.getPaymentId()).append("  EGP ").append(UiUtil.money(p.getAmount()))
                        .append("  ").append(p.getMethod()).append("  ").append(p.getPaidAt().format(UiUtil.DATE_TIME)).append('\n');
            }
            TextArea area = new TextArea(sb.toString());
            area.setEditable(false);
            area.setStyle("-fx-font-family: 'Consolas', 'Monospaced';");
            area.setPrefSize(560, 380);
            Dialog<ButtonType> d = new Dialog<>();
            d.setTitle("Invoice details");
            d.getDialogPane().setContent(area);
            d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
            d.showAndWait();
        }
    }
}

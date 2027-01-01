package finalproject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class InvoiceRepository extends FileRepository<Invoice> {

    private PatientRepository patients;

    public InvoiceRepository(DataStore store, PatientRepository patients) {
        super(store, "invoices.txt");
        this.patients = patients;
    }

    @Override
    protected String idOf(Invoice invoice) {
        return invoice.getInvoiceId();
    }

    // An invoice stores the patient's id, its items and its payments.
    // The total, paid amount and status are not saved: they are recalculated on load.
    @Override
    protected String toLine(Invoice invoice) {
        List<String> items = new ArrayList<>();
        for (InvoiceItem item : invoice.getItems()) {
            items.add(join(item.getDescription(),
                    String.valueOf(item.getQuantity()),
                    String.valueOf(item.getUnitPrice())));
        }
        List<String> payments = new ArrayList<>();
        for (Payment p : invoice.getPayments()) {
            payments.add(join(p.getPaymentId(),
                    String.valueOf(p.getAmount()),
                    p.getMethod().name(),
                    p.getPaidAt().toString()));
        }
        return join(invoice.getInvoiceId(),
                invoice.getIssuedAt().toString(),
                invoice.getPatient().getPatientId(),
                String.valueOf(invoice.getDiscount()),
                joinList(items),
                joinList(payments));
    }

    @Override
    protected Invoice fromLine(String line) {
        String[] f = split(line);
        Patient patient = patients.findById(f[2]).orElseThrow(
                () -> new DataAccessException("Patient " + f[2] + " not found for invoice " + f[0]));

        Invoice invoice = new Invoice();
        invoice.setInvoiceId(f[0]);
        invoice.setIssuedAt(LocalDateTime.parse(f[1]));
        invoice.setPatient(patient);

        for (String text : splitList(f[4])) {
            String[] i = split(text);
            invoice.addItem(new InvoiceItem(i[0], Integer.parseInt(i[1]), Double.parseDouble(i[2])));
        }
        invoice.setDiscount(Double.parseDouble(f[3]));
        invoice.calculateTotal();

        // replaying the payments rebuilds paidAmount and the status (UNPAID / PARTIALLY_PAID / PAID)
        for (String text : splitList(f[5])) {
            String[] p = split(text);
            invoice.applyPayment(new Payment(p[0], Double.parseDouble(p[1]),
                    PaymentMethod.valueOf(p[2])));
        }
        return invoice;
    }
}

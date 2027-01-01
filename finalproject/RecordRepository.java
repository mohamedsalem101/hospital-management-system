package finalproject;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class RecordRepository extends FileRepository<MedicalRecord> {

    private MedicationRepository medications;

    public RecordRepository(DataStore store, MedicationRepository medications) {
        super(store, "records.txt");
        this.medications = medications;
    }

    @Override
    protected String idOf(MedicalRecord record) {
        return record.getRecordId();
    }

    // ================= save =================

    @Override
    protected String toLine(MedicalRecord record) {
        List<String> consultations = new ArrayList<>();
        for (Consultation c : record.getHistory()) {
            consultations.add(consultationToText(c));
        }
        return join(record.getRecordId(), record.getPatientId(), joinList(consultations));
    }

    private String consultationToText(Consultation c) {
        List<String> tests = new ArrayList<>();
        for (TestRequest t : c.getTests()) {
            tests.add(join(t.getTestId(), t.getTestName(), t.getRequestedAt().toString(),
                    t.getStatus().name(), nz(t.getResult())));
        }
        return join(c.getConsultationId(), c.getPatientId(), c.getDoctorId(),
                c.getStartedAt().toString(),
                nz(c.getSymptoms()), nz(c.getDiagnosis()), nz(c.getNotes()),
                c.getCompletedAt() == null ? "" : c.getCompletedAt().toString(),
                vitalsToText(c.getVitals()),
                joinList(tests),
                prescriptionToText(c.getPrescription()));
    }

    private String vitalsToText(VitalSigns v) {
        if (v == null) {
            return "";
        }
        return join(String.valueOf(v.getTemperature()), v.getBloodPressure(),
                String.valueOf(v.getHeartRate()), String.valueOf(v.getSpo2()));
    }

    private String prescriptionToText(Prescription p) {
        if (p == null) {
            return "";
        }
        List<String> items = new ArrayList<>();
        for (PrescriptionItem item : p.getItems()) {
            items.add(join(item.getMedication().getMedicationId(),
                    item.getDosage(), item.getFrequency(),
                    String.valueOf(item.getDurationDays()),
                    item.getInstructions(),
                    String.valueOf(item.getQuantity()),
                    String.valueOf(item.getDispensedQty())));
        }
        return join(p.getPrescriptionId(), p.getIssuedAt().toString(),
                p.getStatus().name(), joinList(items));
    }

    private String nz(String s) {
        return s == null ? "" : s;
    }

    // ================= load =================

    @Override
    protected MedicalRecord fromLine(String line) {
        String[] f = split(line);
        MedicalRecord record = new MedicalRecord(f[0], f[1]);
        for (String text : splitList(f[2])) {
            record.addConsultation(consultationFromText(text));
        }
        return record;
    }

    private Consultation consultationFromText(String text) {
        String[] f = split(text);
        Consultation c = new Consultation(f[0], f[1], f[2], LocalDateTime.parse(f[3]));

        // fill in the clinical data first; once completed, the consultation rejects changes
        if (!f[4].isEmpty()) {
            c.recordSymptoms(f[4]);
        }
        if (!f[5].isEmpty()) {
            c.recordDiagnosis(f[5]);
        }
        if (!f[6].isEmpty()) {
            c.addNotes(f[6]);
        }
        if (!f[8].isEmpty()) {
            String[] v = split(f[8]);
            c.recordVitals(new VitalSigns(Double.parseDouble(v[0]), v[1],
                    Integer.parseInt(v[2]), Integer.parseInt(v[3])));
        }
        for (String t : splitList(f[9])) {
            c.restoreTest(testFromText(t));
        }
        if (!f[10].isEmpty()) {
            c.attachPrescription(prescriptionFromText(f[10]));
        }
        if (!f[7].isEmpty()) {
            c.restoreCompletedAt(LocalDateTime.parse(f[7]));
        }
        return c;
    }

    private TestRequest testFromText(String text) {
        String[] f = split(text);
        TestRequest test = new TestRequest(f[0], f[1], LocalDateTime.parse(f[2]));
        // replay the allowed transitions to reach the saved status
        switch (TestStatus.valueOf(f[3])) {
            case IN_PROGRESS:
                test.start();
                break;
            case COMPLETED:
                test.start();
                test.complete(f[4]);
                break;
            case CANCELLED:
                test.cancel();
                break;
            default:
                break;
        }
        return test;
    }

    private Prescription prescriptionFromText(String text) {
        String[] f = split(text);
        List<PrescriptionItem> items = new ArrayList<>();
        for (String t : splitList(f[3])) {
            String[] i = split(t);
            Medication medication = medications.findById(i[0]).orElseThrow(
                    () -> new DataAccessException("Medication " + i[0] + " not found for prescription " + f[0]));
            PrescriptionItem item = new PrescriptionItem(medication, i[1], i[2],
                    Integer.parseInt(i[3]), i[4], Integer.parseInt(i[5]));
            item.restoreDispensedQty(Integer.parseInt(i[6]));
            items.add(item);
        }
        return new Prescription(f[0], LocalDateTime.parse(f[1]),
                PrescriptionStatus.valueOf(f[2]), items);
    }
}

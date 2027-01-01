package finalproject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Doctor: call the next patient, run the consultation, request tests, write the prescription. */
public class DoctorPanel extends BasePane {

    private final AppContext ctx;
    private final Doctor doctor;

    // current consultation state
    private Consultation current;
    private Appointment currentAppt;
    private QueueEntry currentEntry;
    private MedicalRecord currentRecord;

    // left side
    private final TableView<QueueEntry> queueTable = UiUtil.table();
    private final TableView<Appointment> apptTable = UiUtil.table();

    // workspace
    private final VBox workspace = new VBox(10);
    private final Label patientInfo = new Label("No active consultation");
    private final TextArea symptoms = new TextArea(), diagnosis = new TextArea(), notes = new TextArea();
    private final TextField temp = new TextField(), bp = new TextField(), hr = new TextField(), spo2 = new TextField();
    private final ListView<TestRequest> testList = new ListView<>();
    private final TextField testName = new TextField();
    private final ObservableList<PrescriptionItem> rxItems = FXCollections.observableArrayList();
    private final TableView<PrescriptionItem> rxTable = UiUtil.table();

    public DoctorPanel(AppContext ctx, Doctor doctor) {
        this.ctx = ctx;
        this.doctor = doctor;
        setPadding(new Insets(0));

        // ----- left: queue + appointments -----
        queueTable.getColumns().add(UiUtil.<QueueEntry>col("Token", QueueEntry::getToken, 60));
        queueTable.getColumns().add(UiUtil.<QueueEntry>col("Patient", e -> {
            Appointment a = ctx.appointmentOf(e.getAppointmentId());
            return a == null ? "?" : a.getPatient().getName();
        }, 130));
        queueTable.getColumns().add(UiUtil.<QueueEntry>col("Priority", e -> e.getPriority().name(), 80));
        apptTable.getColumns().add(UiUtil.<Appointment>col("Time", a -> a.getStartTime().toString(), 55));
        apptTable.getColumns().add(UiUtil.<Appointment>col("Patient", a -> a.getPatient().getName(), 130));
        apptTable.getColumns().add(UiUtil.<Appointment>col("Status", a -> a.getStatus().name(), 90));

        VBox left = new VBox(8,
                UiUtil.title("My patients"),
                new Label("Waiting for me"), queueTable,
                UiUtil.bar(UiUtil.primary("Call next patient", this::callNext)),
                new Label("My appointments today"), apptTable,
                UiUtil.bar(UiUtil.button("Resume in-progress", this::resume),
                        UiUtil.button("Refresh", this::refresh)));
        left.setPadding(new Insets(12));
        left.setPrefWidth(400);
        left.setMinWidth(340);

        // ----- right: workspace -----
        buildWorkspace();
        ScrollPane scroll = new ScrollPane(workspace);
        scroll.setFitToWidth(true);

        SplitPane split = new SplitPane(left, scroll);
        split.setDividerPositions(0.33);
        VBox.setVgrow(split, Priority.ALWAYS);
        getChildren().add(split);
        setWorkspaceActive(false);
        refresh();
    }

    private void buildWorkspace() {
        workspace.setPadding(new Insets(12));
        patientInfo.getStyleClass().add("title");

        symptoms.setPrefRowCount(2);
        diagnosis.setPrefRowCount(2);
        notes.setPrefRowCount(2);
        temp.setPromptText("Temp °C");
        bp.setPromptText("BP 120/80");
        hr.setPromptText("HR bpm");
        spo2.setPromptText("SpO2 %");
        for (TextField f : new TextField[]{temp, bp, hr, spo2}) {
            f.setPrefWidth(95);
        }

        testList.setPrefHeight(110);
        testName.setPromptText("Test name (e.g. CBC)");

        rxTable.setPrefHeight(150);
        rxTable.setItems(rxItems);
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Medication", i -> i.getMedication().getName(), 150));
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Dosage", PrescriptionItem::getDosage, 70));
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Frequency", PrescriptionItem::getFrequency, 80));
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Days", i -> String.valueOf(i.getDurationDays()), 45));
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Qty", i -> String.valueOf(i.getQuantity()), 45));
        rxTable.getColumns().add(UiUtil.<PrescriptionItem>col("Instructions", PrescriptionItem::getInstructions, 150));

        workspace.getChildren().addAll(
                patientInfo,
                UiUtil.bar(UiUtil.button("View patient history", this::viewHistory)),
                new Label("Symptoms"), symptoms,
                new Label("Diagnosis (required to complete)"), diagnosis,
                new Label("Notes"), notes,
                new Label("Vital signs"),
                UiUtil.bar(temp, bp, hr, spo2),
                new Label("Test requests"), testList,
                UiUtil.bar(testName, UiUtil.button("Request test", this::requestTest),
                        UiUtil.button("Start", this::startTest),
                        UiUtil.button("Enter result", this::completeTest),
                        UiUtil.button("Cancel test", this::cancelTest)),
                new Label("Prescription"), rxTable,
                UiUtil.bar(UiUtil.button("Add medication", this::addRxItem),
                        UiUtil.button("Remove selected", this::removeRxItem)),
                UiUtil.bar(UiUtil.button("Save draft", this::saveDraft),
                        UiUtil.primary("Complete consultation", this::completeConsultation)));
    }

    private void setWorkspaceActive(boolean active) {
        workspace.setDisable(!active);
        if (!active) {
            patientInfo.setText("No active consultation - call the next patient or resume one.");
        }
    }

    // ===================== queue / appointments =====================

    private List<QueueEntry> myWaiting() {
        List<QueueEntry> mine = new ArrayList<>();
        for (QueueEntry e : ctx.queue.getWaiting()) {
            Appointment a = ctx.appointmentOf(e.getAppointmentId());
            if (a != null && a.getDoctor().getUserId().equals(doctor.getUserId())) {
                mine.add(e);
            }
        }
        return mine;
    }

    @Override
    public void refresh() {
        queueTable.getItems().setAll(myWaiting());
        List<Appointment> today = new ArrayList<>();
        for (Appointment a : ctx.appointments.findAll()) {
            if (a.getDoctor().getUserId().equals(doctor.getUserId()) && a.getDate().equals(LocalDate.now())) {
                today.add(a);
            }
        }
        today.sort(Comparator.comparing(Appointment::getStartTime));
        apptTable.getItems().setAll(today);
        queueTable.refresh();
        apptTable.refresh();
    }

    private static void check(Result<?> r) {
        if (!r.isSuccess()) {
            throw new IllegalStateException(r.getMessage());
        }
    }

    private void callNext() {
        if (current != null) {
            throw new IllegalStateException("Finish the current consultation first.");
        }
        List<QueueEntry> mine = myWaiting();
        if (mine.isEmpty()) {
            throw new IllegalStateException("There are no waiting patients for you.");
        }
        QueueEntry entry = mine.get(0); // already sorted by the queue's strategy
        Appointment a = ctx.appointmentOf(entry.getAppointmentId());
        check(a.start());
        entry.setStatus(QueueStatus.CALLED);
        ctx.appointments.save(a);
        currentEntry = entry;
        open(a);
        refresh();
    }

    private void resume() {
        if (current != null) {
            throw new IllegalStateException("Finish the current consultation first.");
        }
        Appointment a = apptTable.getSelectionModel().getSelectedItem();
        if (a == null || a.getStatus() != AppointmentStatus.IN_PROGRESS) {
            throw new IllegalStateException("Select one of your IN_PROGRESS appointments.");
        }
        currentEntry = null;
        open(a);
    }

    private void open(Appointment a) {
        currentAppt = a;
        String patientId = a.getPatient().getPatientId();
        currentRecord = ctx.recordOf(patientId);
        Consultation found = null;
        for (Consultation c : currentRecord.getHistory()) {
            if (!c.isCompleted() && c.getDoctorId().equals(doctor.getUserId())) {
                found = c;
                break;
            }
        }
        if (found == null) {
            found = new Consultation(ctx.newId("C-"), patientId, doctor.getUserId(), LocalDateTime.now());
            currentRecord.addConsultation(found);
        }
        current = found;
        ctx.records.save(currentRecord);
        loadFields();
        setWorkspaceActive(true);
    }

    // ===================== consultation form =====================

    private void loadFields() {
        Patient p = currentAppt.getPatient();
        patientInfo.setText(p.getName() + "  |  age " + p.getAge() + "  |  " + p.getPhone());
        symptoms.setText(current.getSymptoms() == null ? "" : current.getSymptoms());
        diagnosis.setText(current.getDiagnosis() == null ? "" : current.getDiagnosis());
        notes.setText(current.getNotes() == null ? "" : current.getNotes());
        VitalSigns v = current.getVitals();
        temp.setText(v == null ? "" : String.valueOf(v.getTemperature()));
        bp.setText(v == null ? "" : v.getBloodPressure());
        hr.setText(v == null ? "" : String.valueOf(v.getHeartRate()));
        spo2.setText(v == null ? "" : String.valueOf(v.getSpo2()));
        testList.getItems().setAll(current.getTests());
        testName.clear();
        rxItems.clear();
    }

    private void clearWorkspace() {
        current = null;
        currentAppt = null;
        currentEntry = null;
        currentRecord = null;
        symptoms.clear();
        diagnosis.clear();
        notes.clear();
        temp.clear();
        bp.clear();
        hr.clear();
        spo2.clear();
        testList.getItems().clear();
        rxItems.clear();
        setWorkspaceActive(false);
    }

    /** Copies the form into the consultation. Blank text fields are skipped by Consultation itself. */
    private void applyFields() {
        current.recordSymptoms(symptoms.getText());
        current.recordDiagnosis(diagnosis.getText());
        current.addNotes(notes.getText());
        boolean any = !temp.getText().trim().isEmpty() || !bp.getText().trim().isEmpty()
                || !hr.getText().trim().isEmpty() || !spo2.getText().trim().isEmpty();
        if (any) {
            VitalSigns v = new VitalSigns(
                    UiUtil.number("Temperature", temp.getText(), 0),
                    UiUtil.required("Blood pressure", bp.getText()),
                    UiUtil.integer("Heart rate", hr.getText(), 0),
                    UiUtil.integer("SpO2", spo2.getText(), 0));
            current.recordVitals(v);
        }
    }

    private void saveDraft() {
        applyFields();
        ctx.records.save(currentRecord);
        UiUtil.info("Draft saved.");
    }

    private void completeConsultation() {
        if (currentAppt.getStatus() != AppointmentStatus.IN_PROGRESS) {
            throw new IllegalStateException("The appointment must be IN_PROGRESS to complete it.");
        }
        applyFields();
        if (!current.canComplete()) {
            throw new IllegalStateException("Record a diagnosis before completing the consultation.");
        }
        if (!UiUtil.confirm("Complete this consultation? It cannot be edited afterwards.")) {
            return;
        }
        if (!rxItems.isEmpty()) {
            Prescription p = new Prescription(ctx.newId("RX-"), LocalDateTime.now(),
                    PrescriptionStatus.PENDING, new ArrayList<>(rxItems));
            if (!current.attachPrescription(p)) {
                throw new IllegalStateException("A prescription is already attached to this consultation.");
            }
        }
        current.complete();
        check(currentAppt.complete());
        ctx.records.save(currentRecord);
        ctx.appointments.save(currentAppt);
        if (currentEntry != null) {
            currentEntry.setStatus(QueueStatus.SERVED);
        }
        ctx.bus.publish(new ConsultationCompleted(current));
        clearWorkspace();
        refresh();
        UiUtil.info("Consultation completed.");
    }

    // ===================== history =====================

    private void viewHistory() {
        StringBuilder sb = new StringBuilder();
        for (Consultation c : currentRecord.getCompletedHistory()) {
            sb.append("=== ").append(c.getStartedAt().format(UiUtil.DATE_TIME)).append(" ===\n");
            sb.append("Symptoms : ").append(c.getSymptoms() == null ? "-" : c.getSymptoms()).append('\n');
            sb.append("Diagnosis: ").append(c.getDiagnosis()).append('\n');
            if (c.getNotes() != null) {
                sb.append("Notes    : ").append(c.getNotes()).append('\n');
            }
            if (c.getVitals() != null) {
                sb.append("Vitals   : ").append(c.getVitals()).append('\n');
            }
            for (TestRequest t : c.getTests()) {
                sb.append("Test     : ").append(t).append(t.getResult() == null ? "" : " -> " + t.getResult()).append('\n');
            }
            if (c.getPrescription() != null) {
                for (PrescriptionItem i : c.getPrescription().getItems()) {
                    sb.append("Rx       : ").append(i.getMedication().getName()).append(' ').append(i.getDosage())
                            .append(", ").append(i.getFrequency()).append(", ").append(i.getDurationDays())
                            .append(" days, qty ").append(i.getQuantity()).append('\n');
                }
            }
            sb.append('\n');
        }
        if (sb.length() == 0) {
            sb.append("No previous completed consultations for this patient.");
        }
        TextArea area = new TextArea(sb.toString());
        area.setEditable(false);
        area.setPrefSize(560, 380);
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("History of " + currentAppt.getPatient().getName());
        d.getDialogPane().setContent(area);
        d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        d.showAndWait();
    }

    // ===================== tests =====================

    private void saveTests() {
        ctx.records.save(currentRecord);
        testList.getItems().setAll(current.getTests());
        testList.refresh();
    }

    private void requestTest() {
        TestRequest t = current.requestTest(testName.getText());
        if (t == null) {
            throw new IllegalStateException("Enter a test name that is not already requested.");
        }
        testName.clear();
        saveTests();
    }

    private TestRequest selectedTest() {
        TestRequest t = testList.getSelectionModel().getSelectedItem();
        if (t == null) {
            throw new IllegalStateException("Select a test first.");
        }
        return t;
    }

    private void startTest() {
        if (!selectedTest().start()) {
            throw new IllegalStateException("This test cannot be started in its current status.");
        }
        saveTests();
    }

    private void completeTest() {
        TestRequest t = selectedTest();
        TextInputDialog d = new TextInputDialog();
        d.setTitle("Test result");
        d.setHeaderText("Result of " + t.getTestName());
        Optional<String> result = d.showAndWait();
        if (result.isPresent()) {
            if (t.getStatus() == TestStatus.REQUESTED) {
                t.start();
            }
            if (!t.complete(result.get())) {
                throw new IllegalStateException("Enter a result; the test must not be cancelled or finished.");
            }
            saveTests();
        }
    }

    private void cancelTest() {
        if (!selectedTest().cancel()) {
            throw new IllegalStateException("This test can no longer be cancelled.");
        }
        saveTests();
    }

    // ===================== prescription =====================

    private void addRxItem() {
        ComboBox<Medication> med = UiUtil.combo(ctx.medications.findAll(),
                m -> m.getName() + " (stock " + m.getStockQty() + ")");
        TextField dosage = new TextField(), frequency = new TextField(), days = new TextField(),
                qty = new TextField(), instructions = new TextField();
        dosage.setPromptText("e.g. 500mg");
        frequency.setPromptText("e.g. 3 times daily");
        UiUtil.formDialog("Add medication to prescription",
                UiUtil.form("Medication", med, "Dosage", dosage, "Frequency", frequency,
                        "Duration (days)", days, "Quantity", qty, "Instructions", instructions),
                () -> {
                    if (med.getValue() == null) {
                        throw new ValidationException("Medication", "Select a medication.");
                    }
                    rxItems.add(new PrescriptionItem(med.getValue(),
                            UiUtil.required("Dosage", dosage.getText()),
                            UiUtil.required("Frequency", frequency.getText()),
                            UiUtil.integer("Duration", days.getText(), 1),
                            instructions.getText().trim(),
                            UiUtil.integer("Quantity", qty.getText(), 1)));
                });
    }

    private void removeRxItem() {
        PrescriptionItem i = rxTable.getSelectionModel().getSelectedItem();
        if (i == null) {
            throw new IllegalStateException("Select a prescription item first.");
        }
        rxItems.remove(i);
    }
}

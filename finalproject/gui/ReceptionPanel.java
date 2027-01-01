package finalproject;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/** Receptionist: patients, appointments (booking, check-in, ...) and the waiting queue. */
public class ReceptionPanel extends TabbedPane {

    public ReceptionPanel(AppContext ctx) {
        addTab("Patients", new PatientsPane(ctx));
        addTab("Appointments", new AppointmentsPane(ctx));
        addTab("Waiting queue", new QueuePane(ctx));
    }

    // ===================== patients =====================
    static class PatientsPane extends BasePane {
        private final AppContext ctx;
        private final TableView<Patient> table = UiUtil.table();
        private final javafx.collections.ObservableList<Patient> data = javafx.collections.FXCollections.observableArrayList();
        private final FilteredList<Patient> filtered = new FilteredList<>(data, p -> true);
        private final TextField search = new TextField();

        PatientsPane(AppContext ctx) {
            this.ctx = ctx;
            table.setItems(filtered);
            table.getColumns().add(UiUtil.<Patient>col("ID", Patient::getPatientId, 90));
            table.getColumns().add(UiUtil.<Patient>col("Name", Patient::getName, 170));
            table.getColumns().add(UiUtil.<Patient>col("Age", p -> String.valueOf(p.getAge()), 50));
            table.getColumns().add(UiUtil.<Patient>col("Phone", Patient::getPhone, 110));
            table.getColumns().add(UiUtil.<Patient>col("Emergency contact", Patient::getEmergencyContact, 120));
            table.getColumns().add(UiUtil.<Patient>col("Address", p -> p.getAddress() == null ? "" : p.getAddress(), 200));

            search.setPromptText("Search by name, phone or ID...");
            search.setPrefWidth(280);
            search.textProperty().addListener((o, a, text) -> {
                String q = text == null ? "" : text.trim().toLowerCase();
                filtered.setPredicate(p -> q.isEmpty() || p.getName().toLowerCase().contains(q)
                        || p.getPhone().contains(q) || p.getPatientId().toLowerCase().contains(q));
            });
            getChildren().addAll(UiUtil.title("Patients"),
                    UiUtil.bar(UiUtil.primary("Register patient", this::register),
                            UiUtil.button("Edit selected", this::edit), search),
                    table);
            refresh();
        }

        @Override
        public void refresh() {
            data.setAll(ctx.patients.findAll());
        }

        private void register() {
            TextField name = new TextField(), phone = new TextField(), address = new TextField(), emergency = new TextField();
            DatePicker dob = new DatePicker();
            UiUtil.formDialog("Register patient",
                    UiUtil.form("Full name", name, "Phone", phone, "Address", address,
                            "Emergency contact", emergency, "Date of birth", dob),
                    () -> ctx.patients.save(new Patient(ctx.newId("P-"), name.getText().trim(),
                            phone.getText().trim(), address.getText().trim(),
                            emergency.getText().trim(), dob.getValue())));
            refresh();
        }

        private void edit() {
            Patient p = table.getSelectionModel().getSelectedItem();
            if (p == null) {
                throw new IllegalStateException("Select a patient first.");
            }
            TextField name = new TextField(p.getName()), phone = new TextField(p.getPhone()),
                    address = new TextField(p.getAddress() == null ? "" : p.getAddress()),
                    emergency = new TextField(p.getEmergencyContact());
            DatePicker dob = new DatePicker(p.getDateofbirth());
            UiUtil.formDialog("Edit patient",
                    UiUtil.form("Full name", name, "Phone", phone, "Address", address,
                            "Emergency contact", emergency, "Date of birth", dob),
                    () -> {
                        p.updateDetails(name.getText().trim(), phone.getText().trim(), address.getText().trim(),
                                emergency.getText().trim(), dob.getValue());
                        ctx.patients.save(p);
                    });
            refresh();
            table.refresh();
        }
    }

    // ===================== appointments =====================
    static class AppointmentsPane extends BasePane {
        private final AppContext ctx;
        private final TableView<Appointment> table = UiUtil.table();
        private final DatePicker day = new DatePicker(LocalDate.now());
        private final CheckBox all = new CheckBox("All dates");

        AppointmentsPane(AppContext ctx) {
            this.ctx = ctx;
            table.getColumns().add(UiUtil.<Appointment>col("ID", Appointment::getAppointmentId, 90));
            table.getColumns().add(UiUtil.<Appointment>col("Patient", a -> a.getPatient().getName(), 160));
            table.getColumns().add(UiUtil.<Appointment>col("Doctor", a -> a.getDoctor().getFullName(), 160));
            table.getColumns().add(UiUtil.<Appointment>col("Date", a -> a.getDate().toString(), 90));
            table.getColumns().add(UiUtil.<Appointment>col("Time", a -> a.getStartTime().toString(), 60));
            table.getColumns().add(UiUtil.<Appointment>col("Status", a -> a.getStatus().name(), 100));

            day.valueProperty().addListener((o, a, b) -> refresh());
            all.selectedProperty().addListener((o, a, b) -> refresh());
            getChildren().addAll(UiUtil.title("Appointments"),
                    UiUtil.bar(new Label("Date:"), day, all),
                    UiUtil.bar(UiUtil.primary("Book appointment", this::book),
                            UiUtil.button("Check in", this::checkIn),
                            UiUtil.button("Reschedule", this::reschedule),
                            UiUtil.button("Mark no-show", this::noShow),
                            UiUtil.danger("Cancel appointment", this::cancel)),
                    table);
            refresh();
        }

        @Override
        public void refresh() {
            List<Appointment> list = new ArrayList<>();
            for (Appointment a : ctx.appointments.findAll()) {
                if (all.isSelected() || day.getValue() == null || a.getDate().equals(day.getValue())) {
                    list.add(a);
                }
            }
            list.sort(Comparator.comparing(Appointment::getDate).thenComparing(Appointment::getStartTime));
            table.getItems().setAll(list);
            table.refresh();
        }

        private Appointment selected() {
            Appointment a = table.getSelectionModel().getSelectedItem();
            if (a == null) {
                throw new IllegalStateException("Select an appointment first.");
            }
            return a;
        }

        private static void check(Result<?> r) {
            if (!r.isSuccess()) {
                throw new IllegalStateException(r.getMessage());
            }
        }

        private static DatePicker futureOnlyPicker(LocalDate initial) {
            DatePicker dp = new DatePicker(initial);
            dp.setDayCellFactory(p -> new DateCell() {
                @Override
                public void updateItem(LocalDate item, boolean empty) {
                    super.updateItem(item, empty);
                    setDisable(empty || item == null || item.isBefore(LocalDate.now()));
                }
            });
            return dp;
        }

        private void book() {
            ComboBox<Patient> patient = UiUtil.combo(ctx.patients.findAll(), p -> p.getName() + " (" + p.getPatientId() + ")");
            ComboBox<Doctor> doctor = UiUtil.combo(ctx.activeDoctors(),
                    d -> d.getFullName() + " - " + d.getSpecialty());
            DatePicker date = futureOnlyPicker(LocalDate.now());
            ComboBox<LocalTime> slot = new ComboBox<>();
            slot.setPrefWidth(300);
            Runnable reload = () -> {
                slot.getItems().setAll(ctx.freeSlots(doctor.getValue(), date.getValue()));
                if (!slot.getItems().isEmpty()) {
                    slot.getSelectionModel().selectFirst();
                }
            };
            doctor.valueProperty().addListener((o, a, b) -> reload.run());
            date.valueProperty().addListener((o, a, b) -> reload.run());

            UiUtil.formDialog("Book appointment",
                    UiUtil.form("Patient", patient, "Doctor", doctor, "Date", date, "Free time slots", slot),
                    () -> {
                        if (patient.getValue() == null || doctor.getValue() == null
                                || date.getValue() == null || slot.getValue() == null) {
                            throw new ValidationException("Appointment", "Choose a patient, doctor, date and time slot.");
                        }
                        if (!ctx.freeSlots(doctor.getValue(), date.getValue()).contains(slot.getValue())) {
                            throw new IllegalStateException("That slot is no longer available.");
                        }
                        Appointment a = new Appointment(ctx.newId("A-"), patient.getValue(), doctor.getValue(),
                                date.getValue(), slot.getValue());
                        ctx.appointments.save(a);
                        ctx.bus.publish(new AppointmentBooked(a));
                    });
            refresh();
        }

        private void checkIn() {
            Appointment a = selected();
            ComboBox<PriorityLevel> priority = new ComboBox<>();
            priority.getItems().addAll(PriorityLevel.values());
            priority.getSelectionModel().select(PriorityLevel.NORMAL);
            UiUtil.formDialog("Check in " + a.getPatient().getName(), UiUtil.form("Priority", priority), () -> {
                check(a.checkIn());
                QueueEntry entry = ctx.queue.checkIn(a, priority.getValue());
                ctx.appointments.save(a);
                ctx.bus.publish(new PatientCheckedIn(entry));
            });
            refresh();
        }

        private void reschedule() {
            Appointment a = selected();
            if (a.getStatus() != AppointmentStatus.BOOKED) {
                throw new IllegalStateException("Only a BOOKED appointment can be rescheduled.");
            }
            DatePicker date = futureOnlyPicker(a.getDate().isBefore(LocalDate.now()) ? LocalDate.now() : a.getDate());
            ComboBox<LocalTime> slot = new ComboBox<>();
            slot.setPrefWidth(200);
            Runnable reload = () -> {
                slot.getItems().setAll(ctx.freeSlots(a.getDoctor(), date.getValue()));
                if (!slot.getItems().isEmpty()) {
                    slot.getSelectionModel().selectFirst();
                }
            };
            date.valueProperty().addListener((o, x, y) -> reload.run());
            reload.run();
            UiUtil.formDialog("Reschedule " + a.getAppointmentId(),
                    UiUtil.form("New date", date, "New time", slot), () -> {
                        if (date.getValue() == null || slot.getValue() == null) {
                            throw new ValidationException("Appointment", "Choose a date and a free time slot.");
                        }
                        check(a.reschedule(date.getValue(), slot.getValue()));
                        ctx.appointments.save(a);
                    });
            refresh();
        }

        private void noShow() {
            Appointment a = selected();
            check(a.markNoShow());
            ctx.dropFromQueue(a.getAppointmentId());
            ctx.appointments.save(a);
            refresh();
        }

        private void cancel() {
            Appointment a = selected();
            if (UiUtil.confirm("Cancel appointment " + a.getAppointmentId() + " of " + a.getPatient().getName() + "?")) {
                check(a.cancel());
                ctx.dropFromQueue(a.getAppointmentId());
                ctx.appointments.save(a);
                refresh();
            }
        }
    }

    // ===================== queue =====================
    static class QueuePane extends BasePane {
        private final AppContext ctx;
        private final TableView<QueueEntry> table = UiUtil.table();

        QueuePane(AppContext ctx) {
            this.ctx = ctx;
            ComboBox<QueuePriorityStrategy> strategy = UiUtil.combo(
                    List.of(ctx.fifo, ctx.emergencyFirst), QueuePriorityStrategy::name);
            strategy.setPrefWidth(180);
            strategy.getSelectionModel().select(ctx.fifo);
            strategy.valueProperty().addListener((o, a, b) -> {
                if (b != null) {
                    ctx.queue.setStrategy(b);
                    refresh();
                }
            });

            table.getColumns().add(UiUtil.<QueueEntry>col("#", e -> String.valueOf(table.getItems().indexOf(e) + 1), 40));
            table.getColumns().add(UiUtil.<QueueEntry>col("Token", QueueEntry::getToken, 80));
            table.getColumns().add(UiUtil.<QueueEntry>col("Patient", e -> {
                Appointment a = ctx.appointmentOf(e.getAppointmentId());
                return a == null ? "?" : a.getPatient().getName();
            }, 170));
            table.getColumns().add(UiUtil.<QueueEntry>col("Doctor", e -> {
                Appointment a = ctx.appointmentOf(e.getAppointmentId());
                return a == null ? "?" : a.getDoctor().getFullName();
            }, 170));
            table.getColumns().add(UiUtil.<QueueEntry>col("Priority", e -> e.getPriority().name(), 90));
            table.getColumns().add(UiUtil.<QueueEntry>col("Arrived", e -> e.getArrivedAt().format(UiUtil.DATE_TIME), 130));
            table.setRowFactory(tv -> new TableRow<QueueEntry>() {
                @Override
                protected void updateItem(QueueEntry e, boolean empty) {
                    super.updateItem(e, empty);
                    getStyleClass().remove("low-row");
                    if (!empty && e != null && e.getPriority() == PriorityLevel.EMERGENCY) {
                        getStyleClass().add("low-row");
                    }
                }
            });

            getChildren().addAll(UiUtil.title("Waiting queue"),
                    UiUtil.subtitle("Patients checked in and waiting, ordered by the selected strategy."),
                    UiUtil.bar(new Label("Ordering:"), strategy, UiUtil.button("Refresh", this::refresh)),
                    table);
            refresh();
        }

        @Override
        public void refresh() {
            table.getItems().setAll(ctx.queue.getWaiting());
            table.refresh();
        }
    }
}

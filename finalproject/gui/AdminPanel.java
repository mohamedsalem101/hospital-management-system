package finalproject;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Administrator: users and departments (+ medication inventory as a third tab). */
public class AdminPanel extends TabbedPane {

    public AdminPanel(AppContext ctx, User current) {
        addTab("Users", new UsersPane(ctx, current));
        addTab("Departments", new DepartmentsPane(ctx));
        addTab("Medication inventory", new InventoryPane(ctx));
    }

    // ===================== users =====================
    static class UsersPane extends BasePane {
        private final AppContext ctx;
        private final User current;
        private final TableView<User> table = UiUtil.table();

        UsersPane(AppContext ctx, User current) {
            this.ctx = ctx;
            this.current = current;
            table.getColumns().add(UiUtil.<User>col("Username", User::getUsername, 110));
            table.getColumns().add(UiUtil.<User>col("Full name", User::getFullName, 170));
            table.getColumns().add(UiUtil.<User>col("Role", u -> u.getRole().name(), 110));
            table.getColumns().add(UiUtil.<User>col("Status", u -> u.isActive() ? "Active" : "Inactive", 80));
            table.getColumns().add(UiUtil.<User>col("Details", u -> {
                if (u instanceof Doctor) {
                    Doctor d = (Doctor) u;
                    return d.getSpecialty() + " | " + d.getDepartment().getName() + " | EGP "
                            + UiUtil.money(d.getConsultationFee()) + " | " + d.getAppointmentDurationMin() + " min";
                }
                return "";
            }, 320));
            getChildren().addAll(UiUtil.title("User management"),
                    UiUtil.bar(UiUtil.primary("Add user", this::addUser),
                            UiUtil.danger("Deactivate selected", this::deactivate)),
                    table);
            refresh();
        }

        @Override
        public void refresh() {
            table.getItems().setAll(ctx.allUsers());
        }

        private void addUser() {
            TextField username = new TextField(), fullName = new TextField();
            PasswordField password = new PasswordField();
            ComboBox<Role> role = new ComboBox<>(FXCollections.observableArrayList(Role.values()));
            role.getSelectionModel().select(Role.RECEPTIONIST);

            // doctor-only fields
            TextField specialty = new TextField(), fee = new TextField("200"), duration = new TextField("20");
            TextField start = new TextField("09:00"), end = new TextField("17:00");
            List<Department> activeDepartments = new ArrayList<>();
            for (Department d : ctx.departments.findAll()) {
                if (d.isActive()) {
                    activeDepartments.add(d);
                }
            }
            ComboBox<Department> dept = UiUtil.combo(activeDepartments, Department::getName);
            DayOfWeek[] days = DayOfWeek.values();
            CheckBox[] dayBoxes = new CheckBox[days.length];
            HBox dayRow = new HBox(8);
            for (int i = 0; i < days.length; i++) {
                dayBoxes[i] = new CheckBox(days[i].getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
                dayBoxes[i].setSelected(days[i] != DayOfWeek.FRIDAY);
                dayRow.getChildren().add(dayBoxes[i]);
            }
            VBox doctorBox = new VBox(6, new Label("Doctor details (only used for the DOCTOR role)"),
                    UiUtil.form("Specialty", specialty, "Consultation fee (EGP)", fee,
                            "Appointment length (min)", duration, "Department", dept,
                            "Shift start (HH:mm)", start, "Shift end (HH:mm)", end),
                    new Label("Working days:"), dayRow);
            doctorBox.disableProperty().bind(role.valueProperty().isNotEqualTo(Role.DOCTOR));

            VBox content = new VBox(10,
                    UiUtil.form("Username", username, "Full name", fullName, "Password", password, "Role", role),
                    doctorBox);

            UiUtil.formDialog("Add user", content, () -> {
                String un = UiUtil.required("Username", username.getText());
                String name = UiUtil.required("Full name", fullName.getText());
                String pw = UiUtil.required("Password", password.getText());
                if (pw.length() < 4) {
                    throw new ValidationException("Password", "Password must have at least 4 characters.");
                }
                for (User u : ctx.allUsers()) {
                    if (u.getUsername().equalsIgnoreCase(un)) {
                        throw new ValidationException("Username", "Username '" + un + "' is already taken.");
                    }
                }
                Role r = role.getValue();
                String id = ctx.newId("U-");
                if (r == Role.DOCTOR) {
                    if (dept.getValue() == null) {
                        throw new ValidationException("Department", "Select a department.");
                    }
                    LocalTime from = LocalTime.parse(start.getText().trim());
                    LocalTime to = LocalTime.parse(end.getText().trim());
                    List<WorkingSchedule> schedules = new ArrayList<>();
                    for (int i = 0; i < days.length; i++) {
                        if (dayBoxes[i].isSelected()) {
                            schedules.add(new WorkingSchedule(days[i], from, to));
                        }
                    }
                    if (schedules.isEmpty()) {
                        throw new ValidationException("Working days", "Select at least one working day.");
                    }
                    UserData data = new UserData(id, un, AppContext.hash(pw), name,
                            UiUtil.required("Specialty", specialty.getText()),
                            UiUtil.number("Consultation fee", fee.getText(), 0),
                            UiUtil.integer("Appointment length", duration.getText(), 1),
                            dept.getValue(), schedules);
                    ctx.doctors.save((Doctor) ctx.factories.get(r).create(data));
                } else {
                    ctx.staff.save(ctx.factories.get(r).create(new UserData(id, un, AppContext.hash(pw), name)));
                }
            });
            refresh();
        }

        private void deactivate() {
            User u = table.getSelectionModel().getSelectedItem();
            if (u == null) {
                throw new IllegalStateException("Select a user first.");
            }
            if (u.getUserId().equals(current.getUserId())) {
                throw new IllegalStateException("You cannot deactivate your own account.");
            }
            if (!u.isActive()) {
                throw new IllegalStateException("This user is already inactive.");
            }
            if (UiUtil.confirm("Deactivate " + u.getFullName() + "? They will no longer be able to log in.")) {
                u.deactivate();
                ctx.saveUser(u);
                refresh();
            }
        }
    }

    // ===================== departments =====================
    static class DepartmentsPane extends BasePane {
        private final AppContext ctx;
        private final TableView<Department> table = UiUtil.table();

        DepartmentsPane(AppContext ctx) {
            this.ctx = ctx;
            table.getColumns().add(UiUtil.<Department>col("ID", Department::getDepartmentId, 90));
            table.getColumns().add(UiUtil.<Department>col("Name", Department::getName, 200));
            table.getColumns().add(UiUtil.<Department>col("Status", d -> d.isActive() ? "Active" : "Inactive", 80));
            table.getColumns().add(UiUtil.<Department>col("Doctors", d -> {
                StringBuilder sb = new StringBuilder();
                for (Doctor doc : d.getDoctors()) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append(doc.getFullName());
                }
                return sb.toString();
            }, 350));
            getChildren().addAll(UiUtil.title("Departments"),
                    UiUtil.bar(UiUtil.primary("Add department", this::add),
                            UiUtil.button("Rename", this::rename),
                            UiUtil.button("Activate / Deactivate", this::toggle),
                            UiUtil.button("Assign doctor", this::assign)),
                    table);
            refresh();
        }

        @Override
        public void refresh() {
            table.getItems().setAll(ctx.departments.findAll());
            table.refresh();
        }

        private Department selected() {
            Department d = table.getSelectionModel().getSelectedItem();
            if (d == null) {
                throw new IllegalStateException("Select a department first.");
            }
            return d;
        }

        private void add() {
            TextField name = new TextField();
            UiUtil.formDialog("Add department", UiUtil.form("Name", name),
                    () -> ctx.departments.save(new Department(ctx.newId("D-"), name.getText())));
            refresh();
        }

        private void rename() {
            Department d = selected();
            TextField name = new TextField(d.getName());
            UiUtil.formDialog("Rename department", UiUtil.form("Name", name), () -> {
                d.setName(name.getText());
                ctx.departments.save(d);
            });
            refresh();
        }

        private void toggle() {
            Department d = selected();
            if (d.isActive()) {
                d.deactivate();
            } else {
                d.activate();
            }
            ctx.departments.save(d);
            refresh();
        }

        private void assign() {
            Department d = selected();
            ComboBox<Doctor> doctor = UiUtil.combo(ctx.activeDoctors(),
                    x -> x.getFullName() + " (" + x.getDepartment().getName() + ")");
            UiUtil.formDialog("Assign doctor to " + d.getName(), UiUtil.form("Doctor", doctor), () -> {
                if (doctor.getValue() == null) {
                    throw new ValidationException("Doctor", "Select a doctor.");
                }
                if (!d.addDoctor(doctor.getValue())) {
                    throw new IllegalStateException(
                            "Could not assign: the department is inactive or already has this doctor.");
                }
                ctx.doctors.save(doctor.getValue());
            });
            refresh();
        }
    }
}

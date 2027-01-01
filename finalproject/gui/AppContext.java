package finalproject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Wires the whole application together: repositories, event bus, queue and listeners.
 * The GUI talks to the model only through this object.
 */
public class AppContext {

    public final DataStore store;
    public final DepartmentRepository departments;
    public final DoctorRepository doctors;
    public final StaffRepository staff;
    public final PatientRepository patients;
    public final AppointmentRepository appointments;
    public final MedicationRepository medications;
    public final RecordRepository records;
    public final InvoiceRepository invoices;
    public final FactoryRegistry factories = new FactoryRegistry();

    public final EventBus bus = new EventBus();
    public final DashboardController dashboard = new DashboardController();
    public final ActivityLogger logger = new ActivityLogger(100);
    public final LowStockNotifier lowStock = new LowStockNotifier();

    public final QueuePriorityStrategy fifo = new FifoStrategy();
    public final QueuePriorityStrategy emergencyFirst = new EmergencyFirstStrategy();
    public final QueueManager queue;

    public AppContext() {
        FileDataStoreAdapter files = new FileDataStoreAdapter();
        // every data file lives in the "hospital-data" folder
        this.store = new DataStore() {
            @Override
            public String readAll(String file) {
                return files.readAll("hospital-data/" + file);
            }

            @Override
            public void writeAll(String file, String data) {
                files.writeAll("hospital-data/" + file, data);
            }
        };
        departments = new DepartmentRepository(store);
        doctors = new DoctorRepository(store, departments);
        staff = new StaffRepository(store);
        patients = new PatientRepository(store);
        appointments = new AppointmentRepository(store, patients, doctors);
        medications = new MedicationRepository(store);
        records = new RecordRepository(store, medications);
        invoices = new InvoiceRepository(store, patients);

        bus.subscribe(HospitalEvent.class, dashboard);
        bus.subscribe(HospitalEvent.class, logger);
        bus.subscribe(StockLow.class, lowStock);

        seedIfEmpty();
        doctors.findAll(); // load doctors so every department knows its doctors

        queue = new QueueManager(fifo, rebuildQueueEntries());
        for (Medication m : medications.findAll()) {
            if (m.isLowStock()) {
                lowStock.onEvent(new StockLow(m));
            }
        }
    }

    // ---------- users ----------

    public static String hash(String password) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public List<User> allUsers() {
        List<User> all = new ArrayList<>(staff.findAll());
        all.addAll(doctors.findAll());
        return all;
    }

    public Optional<User> authenticate(String username, String password) {
        if (username == null || password == null) {
            return Optional.empty();
        }
        String h = hash(password);
        for (User u : allUsers()) {
            if (u.getUsername().equalsIgnoreCase(username.trim()) && u.getPasswordHash().equals(h) && u.isActive()) {
                return Optional.of(u);
            }
        }
        return Optional.empty();
    }

    public void saveUser(User u) {
        if (u instanceof Doctor) {
            doctors.save((Doctor) u);
        } else {
            staff.save(u);
        }
    }

    public List<Doctor> activeDoctors() {
        List<Doctor> list = new ArrayList<>();
        for (Doctor d : doctors.findAll()) {
            if (d.isActive()) {
                list.add(d);
            }
        }
        return list;
    }

    // ---------- helpers ----------

    public String newId(String prefix) {
        return prefix + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }

    public Appointment appointmentOf(String appointmentId) {
        return appointments.findById(appointmentId).orElse(null);
    }

    public String patientName(String patientId) {
        return patients.findById(patientId).map(Patient::getName).orElse(patientId);
    }

    /** The patient's medical record; created on first use. */
    public MedicalRecord recordOf(String patientId) {
        for (MedicalRecord r : records.findAll()) {
            if (r.getPatientId().equals(patientId)) {
                return r;
            }
        }
        MedicalRecord record = new MedicalRecord("R-" + patientId, patientId);
        records.save(record);
        return record;
    }

    /** Free start times of a doctor on a date (inside the schedule, on the grid, not already taken). */
    public List<LocalTime> freeSlots(Doctor doctor, LocalDate date) {
        List<LocalTime> out = new ArrayList<>();
        if (doctor == null || date == null) {
            return out;
        }
        Set<LocalTime> taken = new HashSet<>();
        for (Appointment a : appointments.findAll()) {
            if (a.getDoctor().getUserId().equals(doctor.getUserId()) && a.getDate().equals(date)
                    && a.getStatus() != AppointmentStatus.CANCELLED && a.getStatus() != AppointmentStatus.NO_SHOW) {
                taken.add(a.getStartTime());
            }
        }
        int duration = doctor.getAppointmentDurationMin();
        for (WorkingSchedule s : doctor.getSchedules()) {
            if (s.getDayOfWeek() != date.getDayOfWeek()) {
                continue;
            }
            LocalTime t = s.getStartTime();
            while (true) {
                LocalTime next = t.plusMinutes(duration);
                if (next.isBefore(t) || next.isAfter(s.getEndTime())) {
                    break;
                }
                boolean past = date.equals(LocalDate.now()) && t.isBefore(LocalTime.now());
                if (doctor.isAvailable(date, t) && !taken.contains(t) && !past) {
                    out.add(t);
                }
                t = next;
            }
        }
        Collections.sort(out);
        return out;
    }

    /** Removes a waiting patient from the queue (appointment cancelled / no-show). */
    public void dropFromQueue(String appointmentId) {
        for (QueueEntry e : queue.getWaiting()) {
            if (e.getAppointmentId().equals(appointmentId)) {
                queue.markNoResponse(e);
            }
        }
    }

    // ---------- start-up ----------

    private List<QueueEntry> rebuildQueueEntries() {
        // the queue is not saved: patients who are still CHECKED_IN go back into it as NORMAL
        List<QueueEntry> entries = new ArrayList<>();
        int n = 0;
        for (Appointment a : appointments.findAll()) {
            if (a.getStatus() == AppointmentStatus.CHECKED_IN) {
                n++;
                entries.add(new QueueEntry(String.format("Q-%03d", n), a.getAppointmentId(),
                        PriorityLevel.NORMAL, QueueStatus.WAITING, LocalDateTime.now()));
            }
        }
        return entries;
    }

    private void seedIfEmpty() {
        if (!staff.findAll().isEmpty() || !doctors.findAll().isEmpty()) {
            return;
        }
        Department general = new Department("D-GEN", "General Medicine");
        Department cardio = new Department("D-CAR", "Cardiology");
        Department peds = new Department("D-PED", "Pediatrics");
        departments.save(general);
        departments.save(cardio);
        departments.save(peds);

        List<WorkingSchedule> week = new ArrayList<>();
        for (DayOfWeek d : DayOfWeek.values()) {
            if (d != DayOfWeek.FRIDAY) {
                week.add(new WorkingSchedule(d, LocalTime.of(9, 0), LocalTime.of(17, 0)));
            }
        }
        doctors.save(new Doctor("U-DOC1", "dr.ahmed", hash("doctor123"), "Dr. Ahmed Hassan",
                "Cardiology", 300, 20, cardio, week));
        doctors.save(new Doctor("U-DOC2", "dr.sara", hash("doctor123"), "Dr. Sara Mostafa",
                "General Practice", 150, 15, general, week));

        staff.save(factories.get(Role.ADMINISTRATOR).create(
                new UserData("U-ADM", "admin", hash("admin123"), "System Administrator")));
        staff.save(factories.get(Role.RECEPTIONIST).create(
                new UserData("U-REC", "reception", hash("reception123"), "Mona Reception")));
        staff.save(factories.get(Role.PHARMACIST).create(
                new UserData("U-PHA", "pharmacy", hash("pharmacy123"), "Omar Pharmacist")));
        staff.save(factories.get(Role.ACCOUNTANT).create(
                new UserData("U-ACC", "accounts", hash("accounts123"), "Laila Accountant")));

        medications.save(new Medication("M-001", "Paracetamol 500mg", 5.0, 200, 50));
        medications.save(new Medication("M-002", "Amoxicillin 500mg", 25.0, 120, 40));
        medications.save(new Medication("M-003", "Ibuprofen 400mg", 12.0, 80, 30));
        medications.save(new Medication("M-004", "Omeprazole 20mg", 18.0, 15, 20));

        patients.save(new Patient("P-DEMO01", "Mohamed Ali", "01012345678", "Alexandria",
                "01098765432", LocalDate.of(1990, 5, 12)));
    }
}

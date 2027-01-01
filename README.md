# Hospital Management System

A desktop hospital management application written in **Java** with a **JavaFX** interface. It covers the full patient journey: registering a patient, booking and checking in an appointment, waiting in a priority queue, a doctor consultation with tests and a prescription, dispensing medication at the pharmacy, and billing and payment.

Data is saved in plain text files, so there is no database to install.

---

## Screenshots

![Login](screenshots/login.png)
![Dashboard](screenshots/dashboard.png)
![Patients](screenshots/patients.png)
![Consultation](screenshots/consultation.png)

---

## Table of contents

1. [Features](#features)
2. [Roles and permissions](#roles-and-permissions)
3. [Requirements](#requirements)
4. [Build and run](#build-and-run)
5. [Demo accounts](#demo-accounts)
6. [Using the application](#using-the-application)
7. [Design patterns used](#design-patterns-used)
8. [Architecture](#architecture)
9. [Project structure](#project-structure)
10. [Data storage](#data-storage)
11. [Business rules](#business-rules)
12. [Known limitations](#known-limitations)

---

## Features

- **Login and role-based access.** Each user sees only the screens their role allows.
- **User management.** Add users, activate and deactivate accounts, and create doctors with a specialty, fee, appointment length, department and weekly schedule.
- **Departments.** Add, rename, activate or deactivate departments and assign doctors to them.
- **Patients.** Register and edit patients, with search by name, phone or ID.
- **Appointments.** Book into free time slots, check in, reschedule, cancel and mark as no-show.
- **Waiting queue.** Check-in creates a token such as `Q-001`. The queue can be ordered **FIFO** or **Emergency First**.
- **Consultations.** The doctor calls the next patient, records symptoms, diagnosis, notes and vital signs, requests lab tests, writes a prescription and can view the patient's history.
- **Pharmacy.** Dispense prescription items in full or in part, with stock checks.
- **Inventory.** Add medications, restock them, and get low-stock warnings.
- **Billing.** Build invoices from a consultation fee, medications, an optional extra service fee and a percentage discount. Record cash, card or insurance payments, including partial payments.
- **Dashboard.** Live counters, recent activity and low-stock medications.
- **Persistence.** All data is saved to text files and reloaded on start-up.

---

## Roles and permissions

| Role | Permissions | Screens |
|---|---|---|
| Administrator | `MANAGE_USERS`, `MANAGE_DEPARTMENTS`, `VIEW_REPORTS` | Dashboard, Administration (Users, Departments, Medication inventory) |
| Receptionist | `BOOK_APPOINTMENT`, `MANAGE_QUEUE` | Dashboard, Reception (Patients, Appointments, Waiting queue) |
| Doctor | `CONDUCT_CONSULTATION` | Dashboard, Consultations |
| Pharmacist | `DISPENSE_MEDICATION` | Dashboard, Pharmacy (Prescriptions, Medication inventory) |
| Accountant | `RECORD_PAYMENT`, `VIEW_REPORTS` | Dashboard, Billing (New invoice, Invoices and payments) |

Deactivated users cannot log in, and `hasPermission()` returns `false` for them.

---

## Requirements

- **JDK 17 or newer** (the code uses `record`, and JavaFX 21 needs JDK 17+)
- **JavaFX SDK 21** (download from <https://gluonhq.com/products/javafx/>)
- Windows, macOS or Linux (the commands below are for Windows PowerShell)

---

## Build and run

The project is a single package, `finalproject`, with no build tool. Compile the sources into an output folder, then run `HospitalApp`.

### Windows (PowerShell)

Set the path to your JavaFX `lib` folder, then compile:

```powershell
$fx = "D:\path\to\javafx-sdk-21\lib"
cd "D:\path\to\project-root"

$files = Get-ChildItem -Path ".\finalproject" -Filter *.java -Recurse | ForEach-Object { $_.FullName }
javac --module-path $fx --add-modules javafx.controls -d out $files
```

`javac` prints nothing when the compile succeeds. Then run:

```powershell
java --module-path $fx --add-modules javafx.controls -cp out finalproject.HospitalApp
```

### macOS / Linux

```bash
FX=/path/to/javafx-sdk-21/lib
javac --module-path $FX --add-modules javafx.controls -d out finalproject/*.java finalproject/gui/*.java
java  --module-path $FX --add-modules javafx.controls -cp out finalproject.HospitalApp
```

### IDE

Open the project in NetBeans or IntelliJ, add the JavaFX SDK as a library, add the VM options `--module-path <fx lib> --add-modules javafx.controls`, and run `finalproject.HospitalApp`.

> **Important:** `java -cp out` runs the classes that are already compiled. After you edit any `.java` file, run the compile step again, otherwise you will still see the old behaviour.

> Data is saved in a `hospital-data` folder **relative to the folder you launch from**. Always start the app from the same folder, or your saved data will not appear.

---

## Demo accounts

On the first run, when no users exist, the app creates sample data: three departments, two doctors, four staff accounts, four medications and one demo patient.

| Username | Password | Role |
|---|---|---|
| `admin` | `admin123` | Administrator |
| `reception` | `reception123` | Receptionist |
| `dr.ahmed` | `doctor123` | Doctor (Cardiology) |
| `dr.sara` | `doctor123` | Doctor (General Practice) |
| `pharmacy` | `pharmacy123` | Pharmacist |
| `accounts` | `accounts123` | Accountant |

To reset everything to the demo data, close the app and delete the `hospital-data` folder.

---

## Using the application

A typical day follows this flow, switching accounts as you go:

1. **Reception** registers a patient (*Reception → Patients → Register patient*).
2. **Reception** books an appointment (*Appointments → Book appointment*). Only free slots inside the doctor's schedule are offered.
3. When the patient arrives, **Reception** clicks *Check in* and picks a priority (Normal, Urgent or Emergency). The patient gets a queue token.
4. **The doctor** opens *Consultations* and clicks *Call next patient*. The workspace opens with symptoms, diagnosis, notes, vitals, tests and prescription.
5. **The doctor** records a diagnosis (required) and clicks *Complete consultation*. A completed consultation can no longer be edited.
6. **The pharmacist** opens *Pharmacy → Prescriptions* and dispenses the items. Stock is deducted, and low stock triggers a warning.
7. **The accountant** opens *Billing → New invoice*, selects the patient and the completed consultation, optionally adds an extra fee or discount, and creates the invoice.
8. **The accountant** records payments in *Invoices and payments*. Partial payments are allowed, and the status moves from `UNPAID` to `PARTIALLY_PAID` to `PAID`.

The **administrator** manages users, departments and medication stock. To bring back a deactivated account, select the user and click **Activate selected**.

---

## Design patterns used

| Pattern | Where |
|---|---|
| **State** | `AppointmentState` with `BookedState`, `CheckedInState`, `InProgressState`, `CompletedState`, `CancelledState`, `NoShowState` |
| **Strategy** | `QueuePriorityStrategy` with `FifoStrategy` and `EmergencyFirstStrategy` |
| **Factory** | `UserFactory` with one factory per role, looked up through `FactoryRegistry` |
| **Builder** | `InvoiceBuilder` assembles and validates an `Invoice` |
| **Decorator** | `ChargeCalculator` with `BaseChargeCalculator`, `AdditionalServiceDecorator` and `DiscountDecorator` |
| **Observer** | `EventBus` with `HospitalEventListener` implementations (`DashboardController`, `ActivityLogger`, `LowStockNotifier`, status bar) |
| **Repository** | `Repository<T>` and `FileRepository<T>` with one concrete repository per entity |
| **Template Method** | `FileRepository<T>` defines load and save; subclasses supply the line format |
| **Adapter** | `FileDataStoreAdapter` adapts `java.nio.file.Files` to the `DataStore` interface |

---

## Architecture

The code is layered so the GUI never touches files directly.

```
 JavaFX screens  (HospitalApp, *Panel, UiUtil)
        |
    AppContext        wires everything together
        |
 Domain model   (User, Patient, Appointment, Consultation, Invoice, ...)
 Events         (EventBus + HospitalEvent classes)
        |
 Repositories   (FileRepository<T> subclasses)
        |
 DataStore      (FileDataStoreAdapter -> text files in hospital-data/)
```

### Appointment state machine

```
BOOKED ----------> CHECKED_IN ----------> IN_PROGRESS ----------> COMPLETED
   |                   |
   +--> CANCELLED      +--> CANCELLED
   +--> NO_SHOW        +--> NO_SHOW
```

`COMPLETED`, `CANCELLED` and `NO_SHOW` are final. Invalid transitions return `Result.fail(...)` with a clear message. Only a `BOOKED` appointment can be rescheduled.

### Events

Screens and services publish events on the `EventBus`. Listeners react without the publisher knowing about them.

| Event | Published when |
|---|---|
| `AppointmentBooked` | An appointment is booked |
| `PatientCheckedIn` | A patient is checked in to the queue |
| `ConsultationCompleted` | A doctor completes a consultation |
| `MedicationDispensed` | The pharmacist dispenses an item |
| `StockLow` | A medication falls to or below its reorder level |
| `InvoicePaid` | A payment is recorded |

### Error handling

- `HospitalException` is the base class, with an error code and a user-friendly message: `ValidationException`, `UnauthorizedException`, `InsufficientStockException`, `InvalidStateTransitionException`, `PersistenceException`.
- `DataAccessException` is used for real data-source failures (unreadable or corrupt files).
- `Result<T>` is used for state transitions, so a failure is a normal return value, not an exception.
- In the GUI, `UiUtil.button(...)` and `UiUtil.formDialog(...)` catch exceptions and show them in a dialog instead of crashing the screen.

---

## Project structure

All source files are in the `finalproject` package.

| Area | Files |
|---|---|
| **Entry point and wiring** | `HospitalApp`, `AppContext` |
| **Users and security** | `User`, `Administrator`, `Receptionist`, `Doctor`, `Pharmacist`, `Accountant`, `Role`, `Permission`, `UserData`, `UserFactory`, `FactoryRegistry` and the five role factories |
| **Organisation** | `Department`, `WorkingSchedule` |
| **Patients and appointments** | `Patient`, `Appointment`, `AppointmentStatus`, `AppointmentState` and its six state classes |
| **Queue** | `QueueManager`, `QueueEntry`, `QueueStatus`, `PriorityLevel`, `QueuePriorityStrategy`, `FifoStrategy`, `EmergencyFirstStrategy` |
| **Clinical** | `MedicalRecord`, `Consultation`, `VitalSigns`, `TestRequest`, `TestStatus`, `Prescription`, `PrescriptionItem`, `PrescriptionStatus` |
| **Pharmacy** | `Medication` |
| **Billing** | `Invoice`, `InvoiceItem`, `InvoiceBuilder`, `InvoiceStatus`, `Payment`, `PaymentMethod`, `ChargeCalculator`, `BaseChargeCalculator`, `ChargeDecorator`, `AdditionalServiceDecorator`, `DiscountDecorator` |
| **Events** | `EventBus`, `HospitalEvent`, `HospitalEventListener`, the six event classes, `DashboardController`, `ActivityLogger`, `LowStockNotifier` |
| **Persistence** | `Repository`, `FileRepository`, `DataStore`, `FileDataStoreAdapter`, and the repositories for departments, doctors, staff, patients, appointments, medications, records and invoices |
| **Exceptions** | `HospitalException` and its subclasses, `DataAccessException` |
| **GUI** | `BasePane`, `TabbedPane`, `DashboardPanel`, `AdminPanel`, `ReceptionPanel`, `DoctorPanel`, `PharmacyPanel`, `InventoryPane`, `BillingPanel`, `UiUtil` |

---

## Data storage

Every repository saves one text file under `hospital-data/`:

| File | Content |
|---|---|
| `departments.txt` | Departments |
| `doctors.txt` | Doctors (stores the department id) |
| `staff.txt` | Admin, receptionist, pharmacist and accountant users |
| `patients.txt` | Patients |
| `appointments.txt` | Appointments (stores patient and doctor ids) |
| `medications.txt` | Medications and stock |
| `records.txt` | Medical records with consultations, tests and prescriptions |
| `invoices.txt` | Invoices with items and payments |

Format details:

- One line per item, with fields separated by `|`. The characters `|`, `\` and newline inside a field are escaped.
- Nested data (for example the items of an invoice) is stored as a list inside one field.
- Writes go to a `.tmp` file first and then replace the real file, so a failed save does not damage existing data.
- Repositories load once and keep the items in memory.

---

## Business rules

- **Patients:** the name must contain letters and spaces only. Phone and emergency contact must be digits only. The date of birth cannot be in the future.
- **Doctors:** an active department, a positive appointment length, a non-negative fee and at least one working schedule are required. Schedules on the same day cannot overlap.
- **Slots:** a slot is free if it is inside the doctor's schedule, aligned to the appointment length, not already taken, and not in the past. Cancelled and no-show appointments free their slot.
- **Vital signs:** temperature 30 to 45 °C, blood pressure in the form `120/80` with systolic above diastolic, heart rate 20 to 250, SpO2 50 to 100.
- **Consultations:** a diagnosis is required to complete one. Once completed, it can no longer be edited. Test requests follow `REQUESTED → IN_PROGRESS → COMPLETED` (or `CANCELLED`), and duplicate active requests are rejected.
- **Prescriptions:** an item cannot be dispensed beyond its remaining quantity or beyond the available stock.
- **Invoices:** the discount cannot exceed the subtotal, and a payment cannot exceed the remaining balance. Each consultation can be invoiced once.
- **Users:** usernames are unique, passwords need at least 4 characters, and you cannot deactivate your own account.

---

## Known limitations

- Passwords are hashed with plain SHA-256 and no salt. That is fine for a course project but not for production.
- The waiting queue is not saved. After a restart, patients still `CHECKED_IN` return to the queue with `NORMAL` priority and new tokens.
- Dashboard counters only count events since the application started. Revenue is calculated from saved invoices.
- Each invoice stores a zero-priced `Ref <consultationId>` item to remember which consultation it belongs to. It is hidden in the invoice details view.
- Money is stored as `double`, which is acceptable here but not ideal for real accounting.
- Files are not locked, so run only one instance of the app at a time.

---

## Authors

Course final project, Hospital Management System.

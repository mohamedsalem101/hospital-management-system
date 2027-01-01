package finalproject;

/** Stores every non-doctor user (admin, receptionist, pharmacist, accountant). Doctors live in DoctorRepository. */
public class StaffRepository extends FileRepository<User> {

    private final FactoryRegistry factories = new FactoryRegistry();

    public StaffRepository(DataStore store) {
        super(store, "staff.txt");
    }

    @Override
    protected String idOf(User u) {
        return u.getUserId();
    }

    @Override
    protected String toLine(User u) {
        return join(u.getUserId(), u.getUsername(), u.getPasswordHash(), u.getFullName(),
                u.getRole().name(), String.valueOf(u.isActive()));
    }

    @Override
    protected User fromLine(String line) {
        String[] f = split(line);
        Role role = Role.valueOf(f[4]);
        User user = factories.get(role).create(new UserData(f[0], f[1], f[2], f[3]));
        if (!Boolean.parseBoolean(f[5])) {
            user.deactivate();
        }
        return user;
    }
}

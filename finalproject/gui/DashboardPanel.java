package finalproject;

import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Live counters (DashboardController), recent activity (ActivityLogger) and low stock (LowStockNotifier). */
public class DashboardPanel extends BasePane {

    private final AppContext ctx;
    private final Label booked = value(), checkedIn = value(), consultations = value(),
            dispensed = value(), payments = value(), revenue = value();
    private final ListView<String> lowStockList = new ListView<>();
    private final ListView<String> activityList = new ListView<>();

    public DashboardPanel(AppContext ctx) {
        this.ctx = ctx;
        FlowPane cards = new FlowPane(12, 12,
                card("Appointments booked", booked), card("Patients checked in", checkedIn),
                card("Consultations completed", consultations), card("Medications dispensed", dispensed),
                card("Payments received", payments), card("Revenue collected (EGP)", revenue));

        VBox low = new VBox(6, new Label("Low stock medications"), lowStockList);
        VBox act = new VBox(6, new Label("Recent activity (newest first)"), activityList);
        VBox.setVgrow(lowStockList, Priority.ALWAYS);
        VBox.setVgrow(activityList, Priority.ALWAYS);
        HBox lists = new HBox(12, low, act);
        HBox.setHgrow(low, Priority.ALWAYS);
        HBox.setHgrow(act, Priority.ALWAYS);
        VBox.setVgrow(lists, Priority.ALWAYS);

        getChildren().addAll(UiUtil.title("Dashboard"),
                UiUtil.subtitle("Counters show events since the application was started."), cards, lists);

        ctx.dashboard.setOnChange(() -> Platform.runLater(this::refresh));
        refresh();
    }

    private static Label value() {
        Label l = new Label("0");
        l.getStyleClass().add("stat-value");
        return l;
    }

    private static Node card(String name, Label value) {
        Label n = new Label(name);
        n.getStyleClass().add("stat-name");
        VBox box = UiUtil.card(value, n);
        box.setPrefWidth(200);
        return box;
    }

    @Override
    public void refresh() {
        booked.setText(String.valueOf(ctx.dashboard.getBookedCount()));
        checkedIn.setText(String.valueOf(ctx.dashboard.getCheckedInCount()));
        consultations.setText(String.valueOf(ctx.dashboard.getCompletedConsultations()));
        dispensed.setText(String.valueOf(ctx.dashboard.getDispensedCount()));
        payments.setText(String.valueOf(ctx.dashboard.getPaymentsCount()));
        double total = 0;
        for (Invoice i : ctx.invoices.findAll()) {
            total += i.getPaidAmount();
        }
        revenue.setText(UiUtil.money(total));

        List<String> low = new ArrayList<>();
        for (StockLow s : ctx.lowStock.getLowItems()) {
            low.add(s.describe());
        }
        lowStockList.getItems().setAll(low);
        activityList.getItems().setAll(ctx.logger.getRecent());
    }
}

package finalproject;

import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/** Medication stock: add new medications and restock existing ones. */
public class InventoryPane extends BasePane {

    private final AppContext ctx;
    private final TableView<Medication> table = UiUtil.table();

    public InventoryPane(AppContext ctx) {
        this.ctx = ctx;
        table.getColumns().add(UiUtil.<Medication>col("ID", Medication::getMedicationId, 80));
        table.getColumns().add(UiUtil.<Medication>col("Name", Medication::getName, 220));
        table.getColumns().add(UiUtil.<Medication>col("Unit price (EGP)", m -> UiUtil.money(m.getUnitPrice()), 110));
        table.getColumns().add(UiUtil.<Medication>col("In stock", m -> String.valueOf(m.getStockQty()), 80));
        table.getColumns().add(UiUtil.<Medication>col("Reorder level", m -> String.valueOf(m.getReorderLevel()), 100));
        table.getColumns().add(UiUtil.<Medication>col("State", m -> m.isLowStock() ? "LOW STOCK" : "OK", 100));
        table.setRowFactory(tv -> new TableRow<Medication>() {
            @Override
            protected void updateItem(Medication m, boolean empty) {
                super.updateItem(m, empty);
                getStyleClass().remove("low-row");
                if (!empty && m != null && m.isLowStock()) {
                    getStyleClass().add("low-row");
                }
            }
        });
        getChildren().addAll(UiUtil.title("Medication inventory"),
                UiUtil.bar(UiUtil.primary("Add medication", this::add),
                        UiUtil.button("Restock selected", this::restock),
                        UiUtil.button("Refresh", this::refresh)),
                table);
        refresh();
    }

    @Override
    public void refresh() {
        table.getItems().setAll(ctx.medications.findAll());
    }

    private void add() {
        TextField name = new TextField(), price = new TextField(), stock = new TextField(), reorder = new TextField("20");
        UiUtil.formDialog("Add medication",
                UiUtil.form("Name", name, "Unit price (EGP)", price, "Initial stock", stock, "Reorder level", reorder),
                () -> {
                    Medication m = new Medication(ctx.newId("M-"),
                            UiUtil.required("Name", name.getText()),
                            UiUtil.number("Unit price", price.getText(), 0),
                            UiUtil.integer("Initial stock", stock.getText(), 0),
                            UiUtil.integer("Reorder level", reorder.getText(), 0));
                    ctx.medications.save(m);
                    if (m.isLowStock()) {
                        ctx.bus.publish(new StockLow(m));
                    }
                });
        refresh();
    }

    private void restock() {
        Medication m = table.getSelectionModel().getSelectedItem();
        if (m == null) {
            throw new IllegalStateException("Select a medication first.");
        }
        TextField qty = new TextField();
        UiUtil.formDialog("Restock " + m.getName(), UiUtil.form("Quantity to add", qty), () -> {
            int add = UiUtil.integer("Quantity", qty.getText(), 1);
            // Medication has no restock method, so it is replaced by an updated copy with the same id
            Medication updated = new Medication(m.getMedicationId(), m.getName(), m.getUnitPrice(),
                    m.getStockQty() + add, m.getReorderLevel());
            ctx.medications.save(updated);
            if (!updated.isLowStock()) {
                ctx.lowStock.clear(updated.getMedicationId());
            }
        });
        refresh();
    }
}

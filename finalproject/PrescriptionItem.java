package finalproject;

public class PrescriptionItem {

    private String dosage;
    private String frequency;
    private int durationDays;
    private String instructions;
    private int quantity;
    private int dispensedQty;

    private Medication medication;

    public PrescriptionItem(Medication medication, String dosage, String frequency, int durationDays, String instructions, int quantity) {
        this.medication = medication;
        this.dosage = dosage;
        this.frequency = frequency;
        this.durationDays = durationDays;
        this.instructions = instructions;
        this.quantity = quantity;
        this.dispensedQty = 0;
    }

    public String getDosage() {
        return dosage;
    }

    public String getFrequency() {
        return frequency;
    }

    public int getDurationDays() {
        return durationDays;
    }

    public String getInstructions() {
        return instructions;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getDispensedQty() {
        return dispensedQty;
    }

    public Medication getMedication() {
        return medication;
    }

    public int remainingQty() {
        return quantity - dispensedQty;
    }

    // used by RecordRepository when a saved prescription is loaded
    void restoreDispensedQty(int dispensedQty) {
        this.dispensedQty = dispensedQty;
    }
}
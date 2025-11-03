package Model;

public class InvoiceItemBean {
    private String type;         // "ROOM", "FOOD", "SERVICE", "CHARGE" etc.
    private String title;
    private String description;
    private double qty;
    private double unitPrice;
    private double lineTotal;
    private Integer lineId;      // optional for stable ordering

    public InvoiceItemBean() {}
    public InvoiceItemBean(String type, String title, String description,
                       double qty, double unitPrice, double lineTotal, Integer lineId) {
        this.type = type;
        this.title = title;
        this.description = description;
        this.qty = qty;
        this.unitPrice = unitPrice;
        this.lineTotal = lineTotal;
        this.lineId = lineId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public double getQty() {
        return qty;
    }

    public void setQty(double qty) {
        this.qty = qty;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(double unitPrice) {
        this.unitPrice = unitPrice;
    }

    public double getLineTotal() {
        return lineTotal;
    }

    public void setLineTotal(double lineTotal) {
        this.lineTotal = lineTotal;
    }

    public Integer getLineId() {
        return lineId;
    }

    public void setLineId(Integer lineId) {
        this.lineId = lineId;
    }
   
   


}

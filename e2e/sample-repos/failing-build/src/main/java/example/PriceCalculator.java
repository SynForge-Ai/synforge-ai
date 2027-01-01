package example;

public class PriceCalculator {
  public long totalMicro(long unitMicro, int quantity) {
    String total = unitMicro * quantity;
    return total;
  }
}

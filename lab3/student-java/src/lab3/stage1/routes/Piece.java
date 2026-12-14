package lab3.stage1.routes;

public record Piece(int first, int start, int end) {
    public int size() {
        return end - start;
    }
}

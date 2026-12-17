import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class StudentWorker {
    static int partition(String category, int partitions) {
        return Math.floorMod(category.hashCode(), partitions);
    }

    static void map(Broker.Chunk chunk, int partitions, int level, Broker broker) throws Exception {
        Map<String, Long> localSums = new HashMap<>();
        for (String row : chunk.rows()) {
            Order order = Order.parse(row);
            if (order == null) {
                broker.dlq(row);
                continue;
            }
            if (!order.paid()) {
                continue;
            }
            if (level == 1) {
                // без Combiner: каждый оплаченный заказ уходит отдельной записью
                broker.append(partition(order.category(), partitions), chunk.id() + ":" + order.id(),
                        order.category(), order.amount());
            } else {
                localSums.merge(order.category(), order.amount(), Long::sum);
            }
        }
        for (Map.Entry<String, Long> sum : localSums.entrySet()) {
            String category = sum.getKey();
            broker.append(partition(category, partitions), chunk.id() + ":" + category, category, sum.getValue());
        }
        broker.ack(chunk.tag());
    }

    static void reduce(int partition, int level, Broker broker) throws Exception {
        Set<String> countedKeys = new HashSet<>();
        Map<String, Long> sums = new HashMap<>();
        int batchSize = 100;
        int offset = broker.offset(partition);
        while (true) {
            Broker.Batch batch = broker.read(partition, offset, batchSize);
            if (batch.state() == Broker.State.EOF) {
                break;
            }
            if (batch.state() == Broker.State.WAIT) {
                Thread.sleep(5);
                continue;
            }
            for (Broker.Record record : batch.records()) {
                // после обрыва связи пачка приходит повторно: её записи уже учтены
                if (countedKeys.add(record.key())) {
                    sums.merge(record.category(), record.value(), Long::sum);
                }
                offset = record.offset() + 1;
            }
            broker.commit(partition, offset);
        }
        for (Map.Entry<String, Long> sum : sums.entrySet()) {
            broker.result(partition, sum.getKey(), sum.getValue());
        }
    }

    private record Order(String id, String category, long amount, boolean paid) {
        static Order parse(String row) {
            String[] fields = row.split(",", -1);
            if (fields.length != 4 || fields[0].isBlank() || fields[1].isBlank()) {
                return null;
            }
            if (!isAmount(fields[2]) || !isStatus(fields[3])) {
                return null;
            }
            return new Order(fields[0], fields[1], Long.parseLong(fields[2]), fields[3].equals("PAID"));
        }

        private static boolean isAmount(String amount) {
            if (amount.isEmpty()) {
                return false;
            }
            for (char c : amount.toCharArray()) {
                if (c < '0' || c > '9') {
                    return false;
                }
            }
            try {
                Long.parseLong(amount);
                return true;
            } catch (NumberFormatException overflow) {
                return false; // цифры уже проверены, сюда попадает только число длиннее long
            }
        }

        private static boolean isStatus(String status) {
            return switch (status) {
                case "PAID", "PENDING", "CANCELLED" -> true;
                default -> false;
            };
        }
    }
}

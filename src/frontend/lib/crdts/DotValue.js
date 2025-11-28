export class DotValue {
    constructor(id, event, value) {
        this.id = id;
        this.event = event;
        this.value = value;
    }

    toString() {
        return "DottedValue{" +
                "id=" + this.id +
                ", event=" + this.event +
                ", value=" + this.value +
                '}';
    }
}

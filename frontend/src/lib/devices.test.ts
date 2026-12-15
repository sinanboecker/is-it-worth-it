import { deviceName, parseDevice } from "./devices";

test.each([
  ["Apple iPhone 15 Pro", "Apple", "iPhone 15 Pro", "phone"],
  ["iphone 15", "Apple", "iPhone 15", "phone"],
  ["iPad Air", "Apple", "iPad Air", "tablet"],
  ["MacBook Pro 14", "Apple", "MacBook Pro 14", "laptop"],
  ["samsung  galaxy s24", "Samsung", "Galaxy s24", "phone"],
  ["Galaxy Tab S9", "Samsung", "Galaxy Tab S9", "tablet"],
  ["Galaxy Book 4", "Samsung", "Galaxy Book 4", "laptop"],
  ["Google Pixel 8", "Google", "Pixel 8", "phone"],
  ["Pixel Tablet", "Google", "Pixel Tablet", "tablet"],
  ["ThinkPad X1 Carbon", "Lenovo", "ThinkPad X1 Carbon", "laptop"],
  ["Surface Pro 9", "Microsoft", "Surface Pro 9", "tablet"],
  ["Surface Laptop 5", "Microsoft", "Surface Laptop 5", "laptop"],
  ["Fairphone 5", "Fairphone", "Fairphone 5", "phone"],
  ["Xiaomi Redmi Note 12", "Xiaomi", "Redmi Note 12", "phone"],
  ["Asus ROG Phone 8", "Asus", "ROG Phone 8", "phone"],
  ["Framework Laptop 13", "Framework", "Laptop 13", "laptop"],
  ["Samsung", "Samsung", "", null],
  ["Something 3000", null, "Something 3000", null],
  ["", null, "", null],
])("%s", (input, manufacturer, model, category) => {
  expect(parseDevice(input)).toEqual({ manufacturer, model, category });
});

test("manufacturers entered before are recognized too", () => {
  expect(parseDevice("shiftphone 8", ["Shiftphone"])).toEqual({ manufacturer: "Shiftphone", model: "Shiftphone 8", category: null });
});

test("the manufacturer isn't repeated in a name", () => {
  expect(deviceName({ manufacturer: "Apple", model: "iPhone 15" })).toBe("Apple iPhone 15");
  expect(deviceName({ manufacturer: "Fairphone", model: "Fairphone 5" })).toBe("Fairphone 5");
  expect(deviceName({ manufacturer: null, model: "X" })).toBe("X");
});

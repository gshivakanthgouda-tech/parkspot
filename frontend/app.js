const API_BASE = "http://localhost:8080/api";

const entryForm = document.getElementById("entryForm");
const exitForm = document.getElementById("exitForm");
const simulateBtn = document.getElementById("simulateBtn");
const toastEl = document.getElementById("toast");
const receiptBox = document.getElementById("receiptBox");
const receiptDetails = document.getElementById("receiptDetails");

function showToast(message, isError = false) {
  toastEl.textContent = message;
  toastEl.className = `toast ${isError ? "error" : "success"}`;
  window.clearTimeout(showToast.timer);
  showToast.timer = window.setTimeout(() => toastEl.classList.add("hidden"), 4000);
}

async function fetchStatus() {
  try {
    const response = await fetch(`${API_BASE}/status`);
    if (!response.ok) throw new Error(`Backend returned ${response.status}`);
    const data = await response.json();

    document.getElementById("statCapacity").textContent = data.capacity;
    document.getElementById("statAvailable").textContent = data.available;
    document.getElementById("statOccupied").textContent = data.occupied;
    document.getElementById("statRevenue").textContent = `₹${data.totalRevenue.toFixed(2)}`;
    renderSlots(data.slots);
    renderLogs(data.logs);
  } catch (error) {
    console.error("Failed to connect to Java backend:", error);
  }
}

function renderSlots(slots) {
  const grid = document.getElementById("slotsGrid");
  grid.replaceChildren();

  slots.forEach((slot) => {
    const tile = document.createElement("div");
    tile.className = `slot-tile ${slot.occupied ? "occupied" : "free"}`;

    if (slot.occupied) {
      tile.innerHTML = `
        <div class="slot-num">SLOT #${slot.slotNumber} • ${slot.type}</div>
        <div class="slot-plate">${escapeHtml(slot.licensePlate)}</div>
        <div class="slot-meta">In: ${escapeHtml(slot.entryTime)}</div>
        <div class="slot-meta">Est. Fee: <strong>₹${slot.estimatedFee.toFixed(2)}</strong></div>`;
      tile.title = "Fill the exit gate with this plate";
      tile.addEventListener("click", () => {
        const exitPlate = document.getElementById("exitPlate");
        exitPlate.value = slot.licensePlate;
        exitPlate.focus();
      });
    } else {
      tile.innerHTML = `
        <div class="slot-num">SLOT #${slot.slotNumber}</div>
        <div class="slot-plate text-green">AVAILABLE</div>
        <div class="slot-meta">Ready for Entry</div>`;
    }

    grid.appendChild(tile);
  });
}

function renderLogs(logs) {
  const list = document.getElementById("logsList");
  list.replaceChildren();
  logs.forEach((entry) => {
    const item = document.createElement("li");
    item.textContent = entry;
    list.appendChild(item);
  });
}

function escapeHtml(value) {
  const element = document.createElement("span");
  element.textContent = value;
  return element.innerHTML;
}

entryForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const licensePlate = document.getElementById("entryPlate").value.trim();
  const type = document.getElementById("vehicleType").value;

  try {
    const response = await fetch(`${API_BASE}/entry`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ licensePlate, type })
    });
    const data = await response.json();

    if (!response.ok) {
      showToast(data.error || "Entry failed", true);
    } else {
      showToast(`Parked ${data.licensePlate} (${data.type}) in Slot #${data.slotNumber}`);
      entryForm.reset();
    }
  } catch (error) {
    showToast("Cannot reach Java server on port 8080.", true);
  }
  fetchStatus();
});

exitForm.addEventListener("submit", async (event) => {
  event.preventDefault();
  const licensePlate = document.getElementById("exitPlate").value.trim();

  try {
    const response = await fetch(`${API_BASE}/exit`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ licensePlate })
    });
    const data = await response.json();

    if (!response.ok) {
      showToast(data.error || "Checkout failed", true);
    } else {
      showToast(`Checked out ${data.licensePlate} — Fee: ₹${data.fee.toFixed(2)}`);
      receiptBox.classList.remove("hidden");
      receiptDetails.textContent = `Plate: ${data.licensePlate} (${data.type}) | Slot #${data.slotNumber} | Duration: ${data.durationSeconds}s | Total Paid: ₹${data.fee.toFixed(2)}`;
      exitForm.reset();
    }
  } catch (error) {
    showToast("Cannot reach Java server on port 8080.", true);
  }
  fetchStatus();
});

simulateBtn.addEventListener("click", async () => {
  const sampleVehicles = [
    { licensePlate: `KA05-${Math.floor(1000 + Math.random() * 9000)}`, type: "CAR" },
    { licensePlate: `TS09-${Math.floor(1000 + Math.random() * 9000)}`, type: "BIKE" },
    { licensePlate: `MH12-${Math.floor(1000 + Math.random() * 9000)}`, type: "TRUCK" },
    { licensePlate: `KA01-${Math.floor(1000 + Math.random() * 9000)}`, type: "CAR" }
  ];

  showToast("Dispatching 4 concurrent Entry Threads...");
  await Promise.allSettled(sampleVehicles.map((vehicle) => fetch(`${API_BASE}/entry`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(vehicle)
  })));
  fetchStatus();
});

fetchStatus();
setInterval(fetchStatus, 2000);

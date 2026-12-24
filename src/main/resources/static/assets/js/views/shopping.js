import { api } from "../api.js";
import { formatIsraelDateTime } from "../dates.js";
import {
  $,
  actionButton,
  confirmAction,
  createIcon,
  handleForm,
  notify,
  resetForm,
  runButtonAction,
  textElement
} from "../dom.js";
import { state } from "../state.js";

export const STALE_SHOPPING_MS = 7 * 24 * 60 * 60 * 1000;
const MAX_QUANTITY = 2147483647;

export function isStaleShoppingItem(item, nowMs = Date.now()) {
  const time = new Date(item?.updatedAt).getTime();
  if (Number.isNaN(time)) return false;
  return nowMs - time >= STALE_SHOPPING_MS;
}

export function filterShoppingItems(items, query = "") {
  const normalized = query.trim().toLowerCase();
  if (!normalized) return [...items];
  return items.filter(item =>
    String(item.productName || "").toLowerCase().includes(normalized)
  );
}

export function renderShopping({ onReload, onShowEmpty }) {
  const query = $("#searchInput").value;
  const items = filterShoppingItems(state.shopping, query);

  const grid = $("#shoppingGrid");
  grid.replaceChildren();

  items.forEach(item => {
    const stale = isStaleShoppingItem(item);
    const card = textElement(
      "article",
      `shopping-card${stale ? " is-stale" : ""}`,
      ""
    );

    const header = textElement("div", "shopping-card-header", "");
    header.append(textElement("h3", "shopping-card-title", item.productName));

    const actions = textElement("div", "row-actions", "");
    actions.append(
      actionButton("edit", `עדכון המוצר ${item.productName}`, () =>
        openShopping(item)
      ),
      actionButton(
        "trash",
        `מחיקת המוצר ${item.productName}`,
        () =>
          confirmAction(
            "להסיר מרשימת הקניות?",
            `המוצר ״${item.productName}״ יוסר מהרשימה המשותפת.`,
            async () => {
              await api(`/shopping-items/${item.id}`, "DELETE");
              notify("המוצר הוסר מרשימת הקניות.");
            }
          ),
        true
      )
    );
    header.append(actions);

    const body = textElement("div", "shopping-card-body", "");

    const stepper = textElement("div", "quantity-stepper", "");
    const decBtn = document.createElement("button");
    decBtn.type = "button";
    decBtn.className = "stepper-button";
    decBtn.append(createIcon("minus"));
    decBtn.setAttribute("aria-label", `הפחתת כמות ל${item.productName}`);
    decBtn.title = "הפחתת כמות";
    decBtn.disabled = item.quantity <= 1;

    const qtyBadge = textElement("span", "quantity-badge", String(item.quantity));

    const incBtn = document.createElement("button");
    incBtn.type = "button";
    incBtn.className = "stepper-button";
    incBtn.append(createIcon("plus"));
    incBtn.setAttribute("aria-label", `הוספת יחידה ל${item.productName}`);
    incBtn.title = "הוספת יחידה";
    incBtn.disabled = item.quantity >= MAX_QUANTITY;

    const updateQty = delta => {
      const nextQty = item.quantity + delta;
      if (nextQty < 1 || nextQty > MAX_QUANTITY) return;
      runButtonAction([decBtn, incBtn], async () => {
        await api(`/shopping-items/${item.id}`, "PUT", {
          productName: item.productName,
          quantity: nextQty
        });
        notify(`הכמות של ${item.productName} עודכנה ל־${nextQty}.`);
        await onReload();
      });
    };

    decBtn.addEventListener("click", () => updateQty(-1));
    incBtn.addEventListener("click", () => updateQty(1));

    stepper.append(decBtn, qtyBadge, incBtn);

    const meta = textElement("div", "shopping-card-meta", "");
    const time = textElement("time", "", formatIsraelDateTime(item.updatedAt));
    if (item.updatedAt) time.dateTime = item.updatedAt;
    meta.append(time);
    if (stale) {
      meta.append(
        textElement("span", "stale-badge", "לא עודכן שבוע · ממתין לניקוי")
      );
    }

    body.append(stepper, meta);
    card.append(header, body);
    grid.append(card);
  });

  $("#boardCount").textContent =
    `${items.length} מוצרים מוצגים · ${state.shopping.length} בסך הכול`;
  onShowEmpty(items.length, Boolean(query.trim()));
}

export function openShopping(item) {
  const form = $("#shoppingForm");
  resetForm(form);
  form.elements.namedItem("id").value = item?.id || "";
  $("#shoppingDialogTitle").textContent = item ? "עדכון מוצר" : "מה חסר בבית?";
  $("#productName").value = item?.productName || "";
  $("#productQuantity").value = item?.quantity || 1;
  $("#shoppingDialog").showModal();
  $("#productName").focus();
}

export function initShopping({ onReload }) {
  const quickForm = $("#quickShoppingForm");
  if (quickForm) {
    quickForm.addEventListener("submit", async event => {
      event.preventDefault();
      if (quickForm.dataset.busy === "true") return;
      const nameInput = $("#quickProductName");
      const qtyInput = $("#quickProductQuantity");
      nameInput.value = nameInput.value.trim();
      if (!quickForm.reportValidity()) return;

      const productName = nameInput.value;
      const quantity = Number(qtyInput.value);
      if (!productName) {
        notify("צריך למלא שם מוצר.", true);
        return;
      }
      if (!Number.isInteger(quantity) || quantity < 1 || quantity > MAX_QUANTITY) {
        notify("הכמות חייבת להיות מספר שלם גדול מאפס.", true);
        return;
      }

      quickForm.dataset.busy = "true";
      const submitBtn = $("#quickShoppingSubmit");
      submitBtn.disabled = true;
      try {
        await api("/shopping-items", "POST", { productName, quantity });
        nameInput.value = "";
        qtyInput.value = "1";
        notify("המוצר נוסף לרשימת הקניות.");
        await onReload();
        nameInput.focus();
      } catch (error) {
        notify(error.message, true);
      } finally {
        quickForm.dataset.busy = "false";
        submitBtn.disabled = false;
      }
    });
  }

  handleForm($("#shoppingForm"), async form => {
    const id = form.elements.namedItem("id").value;
    const body = {
      productName: $("#productName").value.trim(),
      quantity: Number($("#productQuantity").value)
    };
    if (!body.productName) throw new Error("צריך למלא שם מוצר.");
    if (!Number.isInteger(body.quantity) || body.quantity < 1) {
      throw new Error("הכמות חייבת להיות מספר שלם גדול מאפס.");
    }
    await api(
      id ? `/shopping-items/${id}` : "/shopping-items",
      id ? "PUT" : "POST",
      body
    );
    $("#shoppingDialog").close();
    notify(
      id
        ? "המוצר עודכן, יחד עם תאריך העדכון."
        : "המוצר נוסף לרשימת הקניות."
    );
    await onReload();
  });
}

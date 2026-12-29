package io.github.csdave420.fluidemc.client;

import io.github.csdave420.fluidemc.FluidEmc;
import io.github.csdave420.fluidemc.FluidListMenu;
import io.github.csdave420.fluidemc.Network;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import moze_intel.projecte.api.capabilities.IKnowledgeProvider;
import moze_intel.projecte.api.capabilities.PECapabilities;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Shows the fluids that the player knows in a grid that can be searched and scrolled
 */
public abstract class FluidListScreen<MENU extends FluidListMenu> extends AbstractContainerScreen<MENU> {

	private static final ResourceLocation SCROLL_THUMB = FluidEmc.rl("textures/gui/fluid_table.png");

	private static final int COLUMNS = 9;
	private static final int ROWS = 4;
	protected static final int GRID_X = 9;
	private static final int GRID_Y = 33;
	private static final int BAR_X = 175;
	private static final int BAR_WIDTH = 12;
	private static final int BAR_HEIGHT = ROWS * 18 - 2;
	private static final int THUMB_HEIGHT = 15;
	private static final int STATUS_TICKS = 80;

	protected static final int DARK = 0x404040;
	protected static final int GREEN = 0x1E7A1E;
	protected static final int RED = 0xA01818;

	/**
	 * A fluid with everything that is needed to show and search it
	 */
	protected record Listed(Network.Entry entry, FluidStack stack, Component name, String searchName, String modId, String searchMod) {

		static Listed of(Network.Entry entry) {
			FluidStack stack = new FluidStack(entry.fluid(), 1_000);
			Component name = stack.getDisplayName();
			ResourceLocation id = ForgeRegistries.FLUIDS.getKey(entry.fluid());
			String modId = id == null ? "" : id.getNamespace();
			return new Listed(entry, stack, name, name.getString().toLowerCase(Locale.ROOT), modId, modId + " " + modName(modId).toLowerCase(Locale.ROOT));
		}
	}

	private final ResourceLocation texture;
	private EditBox searchBox;
	private List<Listed> all = List.of();
	private List<Listed> shown = List.of();
	private boolean received;
	private int firstRow;
	private boolean draggingBar;
	private Component status = Component.empty();
	private int statusColor;
	private int statusTicks;

	protected FluidListScreen(MENU menu, Inventory inventory, Component title, ResourceLocation texture, int height) {
		super(menu, inventory, title);
		this.texture = texture;
		imageWidth = 195;
		imageHeight = height;
		titleLabelX = 9;
	}

	public static void receive(Network.FluidList message) {
		if (Minecraft.getInstance().screen instanceof FluidListScreen<?> screen && screen.menu.containerId == message.windowId()) {
			screen.setFluids(message);
		}
	}

	private void setFluids(Network.FluidList message) {
		received = true;
		all = message.entries().stream().map(Listed::of).sorted(Comparator.comparing(Listed::searchName)).toList();
		if (message.learned() != Fluids.EMPTY) {
			showStatus(Component.translatable("gui.fluidemc.table.learned", new FluidStack(message.learned(), 1_000).getDisplayName()), GREEN);
		}
		search();
	}

	private void search() {
		List<Listed> matching = all;
		for (String word : searchBox.getValue().toLowerCase(Locale.ROOT).trim().split(" +")) {
			if (word.startsWith("@")) {
				String mod = word.substring(1);
				matching = matching.stream().filter(fluid -> fluid.searchMod().contains(mod)).toList();
			} else if (!word.isEmpty()) {
				matching = matching.stream().filter(fluid -> fluid.searchName().contains(word)).toList();
			}
		}
		shown = matching;
		scrollTo(firstRow);
	}

	private int maxFirstRow() {
		return Math.max(0, Mth.positiveCeilDiv(shown.size(), COLUMNS) - ROWS);
	}

	private void scrollTo(int row) {
		firstRow = Mth.clamp(row, 0, maxFirstRow());
	}

	protected void showStatus(Component text, int color) {
		status = text;
		statusColor = color;
		statusTicks = STATUS_TICKS;
	}

	@Override
	protected void init() {
		super.init();
		String search = searchBox == null ? "" : searchBox.getValue();
		searchBox = addRenderableWidget(new EditBox(font, leftPos + 88, topPos + 6, 96, 12, Component.translatable("gui.fluidemc.table.search")));
		searchBox.setHint(Component.translatable("gui.fluidemc.table.search").withStyle(ChatFormatting.DARK_GRAY));
		searchBox.setMaxLength(64);
		searchBox.setValue(search);
		searchBox.setResponder(text -> {
			firstRow = 0;
			search();
		});
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		searchBox.tick();
		if (statusTicks > 0) {
			statusTicks--;
		}
	}

	protected BigInteger getEmc() {
		return minecraft == null || minecraft.player == null ? BigInteger.ZERO
				: minecraft.player.getCapability(PECapabilities.KNOWLEDGE_CAPABILITY).map(IKnowledgeProvider::getEmc).orElse(BigInteger.ZERO);
	}

	@Nullable
	private Listed getFluidAt(double mouseX, double mouseY) {
		int x = Mth.floor(mouseX) - leftPos - GRID_X;
		int y = Mth.floor(mouseY) - topPos - GRID_Y;
		if (x < 0 || y < 0 || x >= COLUMNS * 18 || y >= ROWS * 18) {
			return null;
		}
		int index = (firstRow + y / 18) * COLUMNS + x / 18;
		return index < shown.size() ? shown.get(index) : null;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!searchBox.isMouseOver(mouseX, mouseY)) {
			searchBox.setFocused(false);
		} else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			searchBox.setValue("");
		}
		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (isHovering(BAR_X, GRID_Y, BAR_WIDTH, BAR_HEIGHT, mouseX, mouseY)) {
				draggingBar = true;
				dragBar(mouseY);
				return true;
			}
			Listed fluid = getFluidAt(mouseX, mouseY);
			if (fluid != null) {
				onClicked(fluid);
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	protected abstract void onClicked(Listed fluid);

	/**
	 * Adds what clicking on the fluid does
	 */
	protected abstract void addHints(List<Component> tooltip);

	/**
	 * @return Whether to draw a frame around the fluid
	 */
	protected boolean isSelected(Listed fluid) {
		return false;
	}

	protected static void playClick() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
	}

	private void dragBar(double mouseY) {
		double position = (mouseY - topPos - GRID_Y - THUMB_HEIGHT / 2D) / (BAR_HEIGHT - THUMB_HEIGHT);
		scrollTo((int) Math.round(position * maxFirstRow()));
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (draggingBar) {
			dragBar(mouseY);
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		draggingBar = false;
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
		if (isHovering(GRID_X, GRID_Y, BAR_X + BAR_WIDTH - GRID_X, ROWS * 18, mouseX, mouseY)) {
			scrollTo(firstRow - (int) Math.signum(delta));
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, delta);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (searchBox.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
			//Don't let typed letters close the screen or trigger other keys
			searchBox.keyPressed(key, scanCode, modifiers);
			return true;
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
		super.render(graphics, mouseX, mouseY, partialTick);
		renderTooltip(graphics, mouseX, mouseY);
		Listed fluid = getFluidAt(mouseX, mouseY);
		if (fluid != null) {
			graphics.renderComponentTooltip(font, getTooltip(fluid), mouseX, mouseY);
		} else if (isHovering(GRID_X, 20, 178, 10, mouseX, mouseY) && menu.getCarried().isEmpty()) {
			graphics.renderTooltip(font, Component.translatable("gui.fluidemc.table.emc", EmcFormat.full(getEmc())), mouseX, mouseY);
		}
	}

	private List<Component> getTooltip(Listed fluid) {
		Network.Entry entry = fluid.entry();
		boolean affordable = getEmc().compareTo(BigInteger.valueOf(entry.cost())) >= 0;
		List<Component> tooltip = new ArrayList<>();
		tooltip.add(fluid.name());
		tooltip.add(Component.translatable("gui.fluidemc.table.cost", EmcFormat.full(entry.cost())).withStyle(affordable ? ChatFormatting.YELLOW : ChatFormatting.RED));
		if (entry.sellValue() <= 0) {
			tooltip.add(Component.translatable("gui.fluidemc.table.not_sellable").withStyle(ChatFormatting.GRAY));
		} else if (entry.sellValue() != entry.cost()) {
			tooltip.add(Component.translatable("gui.fluidemc.table.sell_value", EmcFormat.full(entry.sellValue())).withStyle(ChatFormatting.GRAY));
		}
		addHints(tooltip);
		tooltip.add(Component.literal(modName(fluid.modId())).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
		return tooltip;
	}

	private static String modName(String modId) {
		return ModList.get().getModContainerById(modId).map(mod -> mod.getModInfo().getDisplayName()).orElse(modId);
	}

	@Override
	protected void renderBg(@NotNull GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
		graphics.blit(texture, leftPos, topPos, 0, 0, imageWidth, imageHeight);

		int maxFirstRow = maxFirstRow();
		int thumbY = maxFirstRow == 0 ? 0 : (BAR_HEIGHT - THUMB_HEIGHT) * firstRow / maxFirstRow;
		graphics.blit(SCROLL_THUMB, leftPos + BAR_X, topPos + GRID_Y + thumbY, imageWidth + (maxFirstRow == 0 ? BAR_WIDTH : 0), 0, BAR_WIDTH, THUMB_HEIGHT);

		BigInteger emc = getEmc();
		Listed hovered = getFluidAt(mouseX, mouseY);
		for (int cell = 0; cell < COLUMNS * ROWS; cell++) {
			int index = firstRow * COLUMNS + cell;
			if (index >= shown.size()) {
				break;
			}
			Listed fluid = shown.get(index);
			int x = leftPos + GRID_X + cell % COLUMNS * 18;
			int y = topPos + GRID_Y + cell / COLUMNS * 18;
			FluidRendering.draw(graphics, fluid.stack(), x, y, 16, 16);
			if (emc.compareTo(BigInteger.valueOf(fluid.entry().cost())) < 0) {
				graphics.fill(x, y, x + 16, y + 16, 0xA0000000);
			}
			if (fluid == hovered) {
				graphics.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
			}
			if (isSelected(fluid)) {
				graphics.renderOutline(x - 1, y - 1, 18, 18, 0xFFFFD75E);
			}
		}
	}

	@Override
	protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, title, titleLabelX, 8, DARK, false);
		graphics.drawString(font, Component.translatable("gui.fluidemc.table.emc", EmcFormat.shorten(getEmc())), GRID_X, 21, DARK, false);

		if (received && shown.isEmpty()) {
			Component text = Component.translatable(all.isEmpty() ? "gui.fluidemc.table.nothing_known" : "gui.fluidemc.table.nothing_found");
			graphics.drawWordWrap(font, text, GRID_X + 6, GRID_Y + 24, COLUMNS * 18 - 12, 0xFFFFFF);
		}
	}

	/**
	 * @return Whether there was something to show
	 */
	protected boolean renderStatus(GuiGraphics graphics, int y) {
		if (statusTicks > 0) {
			graphics.drawString(font, status, GRID_X, y, statusColor, false);
			return true;
		}
		return false;
	}
}

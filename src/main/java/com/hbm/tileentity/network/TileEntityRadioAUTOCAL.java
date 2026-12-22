package com.hbm.tileentity.network;

import java.util.Locale;

import com.hbm.handler.CompatHandler;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.gui.GUIScreenRadioAUTOCAL;
import com.hbm.module.IParse;
import com.hbm.module.IParse.EnumStatementReturn;
import com.hbm.module.IParse.ParseContext;
import com.hbm.module.ParseMSES1Ext1;
import com.hbm.tileentity.IGUIProvider;
import com.hbm.tileentity.TileEntityTickingBase;
import com.hbm.util.BufferUtil;

import api.hbm.redstoneoverradio.IRORInteractive;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.SimpleComponent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

@Optional.InterfaceList({@Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "OpenComputers")})
public class TileEntityRadioAUTOCAL extends TileEntityTickingBase implements IControlReceiver, IGUIProvider, SimpleComponent, CompatHandler.OCComponent, IRORInteractive {

	public boolean isOn = false;
	public boolean isPaused = false;
	private int pendingSteps = 0;
	public boolean ignoreError = false;
	public boolean autoReboot = false;
	public boolean suspended = false;

	public String[] script = new String[0];
	public IParse msesv1ext = new ParseMSES1Ext1();
	public ParseContext ctx;

	public String[] history = new String[] {"", "", "", "", "", ""};

	@Override
	public void updateEntity() {

		if(!worldObj.isRemote) {

			if(this.worldObj.getTotalWorldTime() % 60 == 0) this.markChanged(); // ensure we're always saved to disk

			if(this.ctx == null) {
				this.ctx = new ParseContext(worldObj);
			}
			if(this.ctx.world != this.worldObj) this.ctx.world = this.worldObj;

			if(!this.isOn && this.autoReboot && !this.isPaused) {
				this.isOn = true;
			}

			if(!this.isOn) this.suspended = false;

			if(this.isOn && !this.suspended && (!this.isPaused || this.pendingSteps > 0)) {

				int emergencyBrake = 100;
				this.ctx.clockProgress += this.ctx.clockSpeed;
				while(this.isOn && emergencyBrake > 0 && (
					this.pendingSteps > 0 
					|| (!this.isPaused && this.ctx.clockProgress >= 1 - 1e-9))) {
					emergencyBrake--;
					boolean stepping = this.pendingSteps > 0;
					if(stepping) this.pendingSteps--;

					if(this.ctx.current == this.script.length) { this.stop("gui.autocal.error.terminated"); break; }
					if(this.ctx.current < 0 || this.ctx.current >= this.script.length) { this.stop("gui.autocal.error.indexOutOfBounds"); break; }

					try {
						int index = this.ctx.current;
						this.ctx.current ++;
						String line = this.script[index];
						double previousClockSpeed = ctx.clockSpeed;
						EnumStatementReturn ret = msesv1ext.eval(ctx, line);
						if(ret == EnumStatementReturn.SKIP) {
							// Apply clockspeed change immediately
							ctx.clockProgress = Math.max(0, ctx.clockProgress + (ctx.clockSpeed - previousClockSpeed));
							if(stepping) pushMsg(index + ": " + line);
						} else {
							ctx.clockProgress = Math.max(0, ctx.clockProgress - 1);
							pushMsg(index + ": " + line);
						}
						this.history[0] = "Buffer: " + ctx.readBuffer();
						if(ret == EnumStatementReturn.END_TICK) { ctx.clockProgress = 0; break; }
						if(ret == EnumStatementReturn.SHUTDOWN) this.stop("gui.autocal.error.shutdownRequested");
						if(!this.ignoreError) {
							if(ret == EnumStatementReturn.UNRECOGNIZED_COMMAND) this.stop("gui.autocal.error.unrecognizedCommand");
							if(ret == EnumStatementReturn.PARAMETER_MISSING) this.stop("gui.autocal.error.parameterMissing");
							if(ret == EnumStatementReturn.PARAMETER_OOB) this.stop("gui.autocal.error.parameterOob");
							if(ret == EnumStatementReturn.PARAMETER_PARSE_ERROR) this.stop("gui.autocal.error.parameterParseError");
							if(ret == EnumStatementReturn.NO_DESTINATION) this.stop("gui.autocal.error.noDestination");
							if(ret == EnumStatementReturn.ARITHMETIC_EXCEPTION) this.stop("gui.autocal.error.arithmeticException");
							if(ret == EnumStatementReturn.BUFFER_EMPTY) this.stop("gui.autocal.error.bufferEmpty");
							if(ret == EnumStatementReturn.UNDEFINED) this.stop("gui.autocal.error.undefinedBehavior");
							if(ret == EnumStatementReturn.STACK_EXCEEDED) this.stop("gui.autocal.error.stackExceeded");
						} else {
							if(ret.error) {
								this.ctx.variables.setString("last_error", ret.name().toLowerCase(Locale.US));
							}
						}
					} catch(Exception ex) {
						this.stop("gui.autocal.error.evaluationUnsuccessful");
					}
				}
				this.ctx.clockProgress %= 1;
			}

			this.networkPackNT(15);
		}
	}

	public void pushMsg(String msg) {

		for(int i = 2; i < history.length; i++) {
			history[i - 1] = history[i];
		}

		history[history.length - 1] = msg;
	}

	public void stop(String reason) {
		this.isOn = false;
		this.pendingSteps = 0;
		this.ctx.turnOff();
		this.pushMsg(reason);
	}

	public void suspend(String reason) {
		this.suspended = true;
		this.pushMsg(reason);
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeBoolean(isOn);
		buf.writeBoolean(isPaused);
		buf.writeBoolean(ignoreError);
		buf.writeBoolean(autoReboot);
		buf.writeBoolean(suspended);
		for(int i = 0; i < history.length; i++) BufferUtil.writeString(buf, this.history[i]);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.isOn = buf.readBoolean();
		this.isPaused = buf.readBoolean();
		this.ignoreError = buf.readBoolean();
		this.autoReboot = buf.readBoolean();
		this.suspended = buf.readBoolean();
		for(int i = 0; i < history.length; i++) this.history[i] = BufferUtil.readString(buf);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);

		this.isOn = nbt.getBoolean("isOn");
		this.isPaused = nbt.getBoolean("isPaused");
		this.pendingSteps = 0;
		this.ignoreError = nbt.getBoolean("ignoreError");
		this.autoReboot = nbt.getBoolean("autoReboot");

		NBTTagList lineList = nbt.getTagList("script", 8);
		this.script = new String[lineList.tagList.size()];
		for(int i = 0; i < script.length; i++) {
			this.script[i] = lineList.getStringTagAt(i);
		}

		this.ctx = new ParseContext(null);
		this.ctx.readFromNBT(nbt, script, msesv1ext);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);

		nbt.setBoolean("isOn", isOn);
		nbt.setBoolean("isPaused", isPaused);
		nbt.setBoolean("ignoreError", ignoreError);
		nbt.setBoolean("autoReboot", autoReboot);
		nbt.setBoolean("suspended", suspended);

		NBTTagList lineList = new NBTTagList();
		for(String line : this.script) {
			lineList.appendTag(new NBTTagString(line));
		}
		nbt.setTag("script", lineList);

		this.ctx.writeToNBT(nbt);
	}

	@Override public Container provideContainer(int ID, EntityPlayer player, World world, int x, int y, int z) { return null; }
	@Override public Object provideGUI(int ID, EntityPlayer player, World world, int x, int y, int z) { return new GUIScreenRadioAUTOCAL(this); }

	@Override
	public boolean hasPermission(EntityPlayer player) {
		return player.getDistanceSq(xCoord + 0.5, yCoord + 1, zCoord + 0.5) <= 15 * 15;
	}

	@Override
	public void receiveControl(EntityPlayer player, NBTTagCompound data) {
		if(data.hasKey("on")) {
			if(this.suspended) this.suspended = false;
			else if(this.isOn) stop("gui.autocal.error.userShutdown");
			else this.isOn = true;
			this.isPaused = false;
			this.pendingSteps = 0;
		}
		if(data.hasKey("resume")) {
			this.suspended = false;
			this.isPaused = false;
			this.pendingSteps = 0;
		}
		if(data.hasKey("step")) {
			this.suspended = false;
			this.isOn = true;
			this.isPaused = true;
			this.pendingSteps++;
		}
		if(data.hasKey("ignore")) this.ignoreError = !this.ignoreError;
		if(data.hasKey("auto")) this.autoReboot = !this.autoReboot;

		if(data.hasKey("payload")) {
			this.ctx.jmp.clear();
			this.script = data.getString("payload").split("\n");
			for(int i = 0; i < script.length; i++) {
				script[i] = script[i].trim();
				this.msesv1ext.generateJumpPoints(ctx, script[i], i);
			}
			if(this.isOn) stop("gui.autocal.error.scriptChanged");
		}

		this.markChanged();
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) bb = AxisAlignedBB.getBoundingBox(xCoord, yCoord, zCoord, xCoord + 1, yCoord + 2, zCoord + 1);
		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	// yay opencomputer stuff
	@Override
	@Optional.Method(modid = "OpenComputers")
	public String getComponentName() {
		return "radio_autocal";
	}

	@Callback(direct = true, limit = 4, doc = "function(buffer: string):boolean -- Changes buffer. This can allow for inter-computer communication. Returns false if buffer was truncated")
	@Optional.Method(modid = "OpenComputers")
	public Object[] setBuffer(Context context, Arguments args) {
		if (ctx != null)
			return new Object[] { ctx.writeBuffer(args.checkString(0)) };
		return new Object[] {};
	}

	@Callback(direct = true, limit = 4, doc = "function():string -- Reads current buffer")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getBuffer(Context context, Arguments args) {
		if (ctx == null)
			return new Object[] { "" };
		return new Object[] { ctx.readBuffer() };
	}

	@Callback(direct = true, limit = 1, doc = "function(script: string) -- Changes the script")
	@Optional.Method(modid = "OpenComputers")
	public Object[] setScript(Context context, Arguments args) {
		String data = args.checkString(0);
		this.ctx.jmp.clear();
		this.script = data.split("\n");
		for(int i = 0; i < script.length; i++) {
			script[i] = script[i].trim();
			this.msesv1ext.generateJumpPoints(ctx, script[i], i);
		}
		if(this.isOn) stop("Script has changed");
		return new Object[] {};
	}

	@Callback(direct = true, limit = 1, doc = "function():string -- Returns current script")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getScript(Context context, Arguments args) {
		String joinedScript = "";
		for(int i = 0; i < script.length; i++) {
			joinedScript = joinedScript + script[i] + "\n";
		}
		return new Object[] { joinedScript };
	}

	@Callback(direct = true, limit = 4, doc = "function(state: boolean) -- Turns on or off the machine")
	@Optional.Method(modid = "OpenComputers")
	public Object[] setState(Context context, Arguments args) {
		boolean state = args.checkBoolean(0);
		if (state) {
			isOn = true;
			isPaused = false;
			pendingSteps = 0;
		} else {
			isPaused = false;
			pendingSteps = 0;
			stop("User requested shutdown");
		}
		return new Object[] {};
	}

	@Callback(direct = true, doc = "function():boolean -- Whenever the machine is currently on")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getState(Context context, Arguments args) {
		return new Object[] { isOn };
	}

	@Callback(direct = true, limit = 4, doc = "function(ignore: boolean) -- Makes the machine ignore errors")
	@Optional.Method(modid = "OpenComputers")
	public Object[] setIgnoreError(Context context, Arguments args) {
		ignoreError = args.checkBoolean(0);
		return new Object[] {};
	}

	@Callback(direct = true, doc = "function():boolean -- Whenever the machine is currently ignoring errors")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getIgnoreError(Context context, Arguments args) {
		return new Object[] { ignoreError };
	}

	@Callback(direct = true, limit = 4, doc = "function(auto: boolean) -- Makes the machine automatically reboot")
	@Optional.Method(modid = "OpenComputers")
	public Object[] setAutoReboot(Context context, Arguments args) {
		autoReboot = args.checkBoolean(0);
		return new Object[] {};
	}

	@Callback(direct = true, doc = "function():boolean -- Whenever the machine automatically reboots")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getAutoReboot(Context context, Arguments args) {
		return new Object[] { autoReboot };
	}

	@Callback(direct = true, limit = 4, doc = "function(index: number):string -- Returns a line in history")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getHistory(Context context, Arguments args) {
		int index = args.checkInteger(0);
		if (index >= 0 && index < history.length) return new Object[] { history[index] };
		else return new Object[] {};
	}

	@Override
	public String[] getFunctionInfo() {
		return new String[] {
				PREFIX_FUNCTION + "enable",
				PREFIX_FUNCTION + "disable",
				PREFIX_FUNCTION + "suspend",
				PREFIX_FUNCTION + "resume",
			};
	}

	@Override
	public String runRORFunction(String name, String[] params) {

		if(name.equals(PREFIX_FUNCTION + "enable") && !this.isOn) {
			this.isOn = true;
		}
		if(name.equals(PREFIX_FUNCTION + "disable") && this.isOn) {
			stop("gui.autocal.error.rorShutdown");
		}
		if(name.equals(PREFIX_FUNCTION + "suspend") && !this.suspended) {
			suspend("gui.autocal.suspended");
		}
		if(name.equals(PREFIX_FUNCTION + "resume") && this.suspended) {
			this.suspended = false;
		}
		markChanged();
		return null;
	}
}

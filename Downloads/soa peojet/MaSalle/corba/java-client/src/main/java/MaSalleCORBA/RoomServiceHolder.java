package MaSalleCORBA;

/**
 * Generated from IDL interface "RoomService".
 *
 * @author JacORB IDL compiler V 3.9
 * @version generated at 7 déc. 2026, 14:51:46
 */

public final class RoomServiceHolder	implements org.omg.CORBA.portable.Streamable{
	 public RoomService value;
	public RoomServiceHolder()
	{
	}
	public RoomServiceHolder (final RoomService initial)
	{
		value = initial;
	}
	public org.omg.CORBA.TypeCode _type()
	{
		return RoomServiceHelper.type();
	}
	public void _read (final org.omg.CORBA.portable.InputStream in)
	{
		value = RoomServiceHelper.read (in);
	}
	public void _write (final org.omg.CORBA.portable.OutputStream _out)
	{
		RoomServiceHelper.write (_out,value);
	}
}

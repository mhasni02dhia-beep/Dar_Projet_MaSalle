package MaSalleCORBA;


/**
 * Generated from IDL interface "RoomService".
 *
 * @author JacORB IDL compiler V 3.9
 * @version generated at 7 déc. 2026, 14:51:46
 */

public abstract class RoomServiceHelper
{
	private volatile static org.omg.CORBA.TypeCode _type;
	public static org.omg.CORBA.TypeCode type ()
	{
		if (_type == null)
		{
			synchronized(RoomServiceHelper.class)
			{
				if (_type == null)
				{
					_type = org.omg.CORBA.ORB.init().create_interface_tc("IDL:MaSalleCORBA/RoomService:1.0", "RoomService");
				}
			}
		}
		return _type;
	}

	public static void insert (final org.omg.CORBA.Any any, final MaSalleCORBA.RoomService s)
	{
			any.insert_Object(s);
	}
	public static MaSalleCORBA.RoomService extract(final org.omg.CORBA.Any any)
	{
		return narrow(any.extract_Object()) ;
	}
	public static String id()
	{
		return "IDL:MaSalleCORBA/RoomService:1.0";
	}
	public static RoomService read(final org.omg.CORBA.portable.InputStream in)
	{
		return narrow(in.read_Object(MaSalleCORBA._RoomServiceStub.class));
	}
	public static void write(final org.omg.CORBA.portable.OutputStream _out, final MaSalleCORBA.RoomService s)
	{
		_out.write_Object(s);
	}
	public static MaSalleCORBA.RoomService narrow(final org.omg.CORBA.Object obj)
	{
		if (obj == null)
		{
			return null;
		}
		else if (obj instanceof MaSalleCORBA.RoomService)
		{
			return (MaSalleCORBA.RoomService)obj;
		}
		else if (obj._is_a("IDL:MaSalleCORBA/RoomService:1.0"))
		{
			MaSalleCORBA._RoomServiceStub stub;
			stub = new MaSalleCORBA._RoomServiceStub();
			stub._set_delegate(((org.omg.CORBA.portable.ObjectImpl)obj)._get_delegate());
			return stub;
		}
		else
		{
			throw new org.omg.CORBA.BAD_PARAM("Narrow failed");
		}
	}
	public static MaSalleCORBA.RoomService unchecked_narrow(final org.omg.CORBA.Object obj)
	{
		if (obj == null)
		{
			return null;
		}
		else if (obj instanceof MaSalleCORBA.RoomService)
		{
			return (MaSalleCORBA.RoomService)obj;
		}
		else
		{
			MaSalleCORBA._RoomServiceStub stub;
			stub = new MaSalleCORBA._RoomServiceStub();
			stub._set_delegate(((org.omg.CORBA.portable.ObjectImpl)obj)._get_delegate());
			return stub;
		}
	}
}

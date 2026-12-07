package MaSalleCORBA;


/**
 * Generated from IDL interface "RoomService".
 *
 * @author JacORB IDL compiler V 3.9
 * @version generated at 7 déc. 2026, 14:51:46
 */

public abstract class RoomServicePOA
	extends org.omg.PortableServer.Servant
	implements org.omg.CORBA.portable.InvokeHandler, MaSalleCORBA.RoomServiceOperations
{
	static private final java.util.HashMap<String,Integer> m_opsHash = new java.util.HashMap<String,Integer>();
	static
	{
		m_opsHash.put ( "getServerStatus", Integer.valueOf(0));
		m_opsHash.put ( "checkAvailability", Integer.valueOf(1));
	}
	private String[] ids = {"IDL:MaSalleCORBA/RoomService:1.0"};
	public MaSalleCORBA.RoomService _this()
	{
		org.omg.CORBA.Object __o = _this_object() ;
		MaSalleCORBA.RoomService __r = MaSalleCORBA.RoomServiceHelper.narrow(__o);
		return __r;
	}
	public MaSalleCORBA.RoomService _this(org.omg.CORBA.ORB orb)
	{
		org.omg.CORBA.Object __o = _this_object(orb) ;
		MaSalleCORBA.RoomService __r = MaSalleCORBA.RoomServiceHelper.narrow(__o);
		return __r;
	}
	public org.omg.CORBA.portable.OutputStream _invoke(String method, org.omg.CORBA.portable.InputStream _input, org.omg.CORBA.portable.ResponseHandler handler)
		throws org.omg.CORBA.SystemException
	{
		org.omg.CORBA.portable.OutputStream _out = null;
		// do something
		// quick lookup of operation
		java.lang.Integer opsIndex = (java.lang.Integer)m_opsHash.get ( method );
		if ( null == opsIndex )
			throw new org.omg.CORBA.BAD_OPERATION(method + " not found");
		switch ( opsIndex.intValue() )
		{
			case 0: // getServerStatus
			{
				_out = handler.createReply();
				java.lang.String tmpResult2 = getServerStatus();
_out.write_string( tmpResult2 );
				break;
			}
			case 1: // checkAvailability
			{
				int _arg0=_input.read_long();
				java.lang.String _arg1=_input.read_string();
				java.lang.String _arg2=_input.read_string();
				_out = handler.createReply();
				java.lang.String tmpResult3 = checkAvailability(_arg0,_arg1,_arg2);
_out.write_string( tmpResult3 );
				break;
			}
		}
		return _out;
	}

	public String[] _all_interfaces(org.omg.PortableServer.POA poa, byte[] obj_id)
	{
		return ids;
	}
}

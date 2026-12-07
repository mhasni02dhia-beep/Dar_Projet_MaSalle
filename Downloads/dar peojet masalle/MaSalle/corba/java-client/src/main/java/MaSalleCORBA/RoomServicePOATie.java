package MaSalleCORBA;

import org.omg.PortableServer.POA;

/**
 * Generated from IDL interface "RoomService".
 *
 * @author JacORB IDL compiler V 3.9
 * @version generated at 7 déc. 2026, 14:51:46
 */

public class RoomServicePOATie
	extends RoomServicePOA
{
	private RoomServiceOperations _delegate;

	private POA _poa;
	public RoomServicePOATie(RoomServiceOperations delegate)
	{
		_delegate = delegate;
	}
	public RoomServicePOATie(RoomServiceOperations delegate, POA poa)
	{
		_delegate = delegate;
		_poa = poa;
	}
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
	public RoomServiceOperations _delegate()
	{
		return _delegate;
	}
	public void _delegate(RoomServiceOperations delegate)
	{
		_delegate = delegate;
	}
	public POA _default_POA()
	{
		if (_poa != null)
		{
			return _poa;
		}
		return super._default_POA();
	}
	public java.lang.String getServerStatus()
	{
		return _delegate.getServerStatus();
	}

	public java.lang.String checkAvailability(int roomId, java.lang.String startDate, java.lang.String endDate)
	{
		return _delegate.checkAvailability(roomId,startDate,endDate);
	}

}

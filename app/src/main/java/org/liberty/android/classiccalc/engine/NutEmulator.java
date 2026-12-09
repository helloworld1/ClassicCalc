package org.liberty.android.classiccalc.engine;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Pure Java implementation of the Nut CPU emulator for the 16C calculator.
 */
public class NutEmulator implements VoyagerEngine {

    public enum NutModel {
        CC_16C
    }

    public interface Callback extends VoyagerEngine.Callback {
    }


    private static final String ROM_16C_HEX = "1cf04e2702382ee0ff23100c1a100c06e30418419d00200030816614a0ee14c14d14614b02404e22003c1061300183e00650003663602e01fd04201c2e03203db1b81060161383e03131950f30ed0fd14e0000c932023100c0650003661773841a100c2d900030420424408406500013007529c36615b1300173660731300123661e90521300143661532263661870882d900030505008c3ef20b0140730810001330600000000001581730f40ec0fe0d71a30cc32721029c1021b82021a80931561770e90ea16f1c900e1551ae26d00c13101801b30420424428410414406e23500806e20c0cf30438c00102318434421d01c38c26904408435c0061d904204e22033005a1bc1702e03e00e100c0910323c83cc3f71300043c83cc2663eb3e015714f0f70eb0ff0d30000cd1820d41731661660d41730d100c09c16b2cc37d0071532cc1bd04f2141bf3141af15409f25401300c14100600605c0041331661661661661661541070540f71661662940d71661660940b71661661661661661662cc13f35414f05408b35602b1301101c614b1663e618331c17d04231c16239c14335612713000615402f29406b1460a339c30201b14607b31c16206319c01b04c0473e60161b63dc2d43eb3860a604400405412d00b0b90223e604801613502c1e104238c0273880010223842450021661661661661661661661661661661661661661661662cc02f0d402f25c02311c01329c0bd00c0b10060d42df3141372141272cc33f31b2cc31b29c1c32cc2790132f32cc1ff0d403f38c0210173540010532e31662cc2770d426716631c15331c1621621661661300501462c43ed0023143c72143b72543872cc14d0071f81bc04603c1e80d43050132bd01215c1660d100c3fd0022cc3cf0d429721c0d100c3e10020f100c38c02f1b81fe0131fe2790020b005e27e10e0880042050242d90001a903221c1d011619604e0b617c09c0aa35c3502d025c3d03d02902d03233e902c05a2e602f21c1d03d03500f605631c22222239c1e61061ee1461e614604e2701b827c3c63c62a222201b13001005a01a2601c62572a017a3db3e621c15005a27a09c31610f1101d63160d71d63160cf3da3da3e616631601f1661d601c1762763160130900a62fc3c621c3d00d01bc0bb0900130d00a62f601f2763da37c06b11c3d03d03e605c3d03ea0aa11c22202b3d011c0aa3e02620a62dc3500be3c33461832842a004e13020430610b13000726023a2a01c63e314626023a23a39c34201f14627a01a1ba25a04603c3ee3ee0b60a63e902c2e602331c24a02305c17d0422ea0272362563cb08c3150233f502c30c03f20c02f3b805e3a804e0a63e80c503220c01f30c0ab3e902c1063f836601f04606326021c2e60531161d031604b0b62362dc2f03e01301fc3db26621c0503bb3e902c10e1303f01e63662030ae26500a3f502c1060562700381b61b63603ce3ce3e30ae1d80ae05e05a00e2e60eb19c2501621d00ba2a015a2763f30dc1d026022639c2a01da2602623e331c22203f2a035c05005009015a26025c1aa3e02762f605f21c1d022a0a61300fd0a636a0170462f03e00260233f502c0e63e902c05e3a804e0e63e83e02cc1410070d402f0d100c16625c3f10022cc0570d402f0d100c0083b30d100c39c0010062cc0272c80d404319c01b0dc2c40440040c40f900635c0443e601638604b0c100c1763e03440440c40841840042c43e00130330730c30830820c20720320120100300700c00800870c70770370170110310710c10810840c40740340140180380780c80880840c50750350151301512a60a604e2701f81bc3663a013000439c05813000b16901404e27035c0903103d01a83c42c41a007026e11c3502903d01b10422600a02e50003cc3600600001b813c31c04a17c1a83e008e1581380e81b81061f827c31c0aa0bc1e806e1983e02dc1502d43f304c3a01ee3e00ee1b817c3d80440cc0130483d813c1a80ee3e031500c3cb31500c3930ee1b817c3d80842cc3a00883e004e15c22239c0131ee1a23f310e1b80ae3e00ae04e2700380ae3e01bc0881e41e80d817817c0a81fc1f804404014c0f41740001bc0881e41e80d817817c0a81fc1f80fc15c1341cc1740743bf2c33be2c41550c51bc0cc0000d30180d62093e51f53e43742e80642d43852e93882e036c2d01de1c01af1b000000033337332f3743323753313763ab0f43990f938d2f628219435307100a2840f129f21a19021f18024b1702371600420d52000231fc0241ff0251fe02600403302103638e2f505323107724e0070340b004918204017f0301ce0201b10103712a03682a137f2a237c2a30282c13b12f33b82f83e21a719d0a81ae1a92ee1aa2ae1ab2bb1ac2b61ad2d81ae2d91af3a007221005120f05221105321815422415522b1563121573131581c21592b315a2b015b2bc15c2b715d2d615e2da15f3ed00838c0633b82e604b2660a60463a81300fd1790142410023083f502c38c0332450080e90543bb2e63e72842ee3bb3c503c3b30e100c3f502c3082e60533b100838c01f0882840e905438b3b81063f80a63e83a30ee2b500824500810605627003839c11a11e0a63ee3ee06e27602b3dc3dc3ee3ee2763db0562363dc3aa3aa06e12a0ae2f03e902c31c36a0273f500827b08619c00a0ae37c0ee2662ab3e902c1d83f82e600102227631c01b3dc3dc2763eb0562700ee0380ae3ea3ea38e38e1d806e31c36a0931aa1d80ae2700ae03823c0ae19c06a2262700ae2f01a619836b0ae2701b635607f04e2f03e902c3b10083f502c3b10083f50082450020ee39320c01732026028c36024c1a103810428801a01e1ba04e3e00a61300df0a605626002e31c26a36a3a02700ee2f00ee3cb2e50181081840a10182cc3a00c82c43e02dd0182e501839c2e20130c80a238633c3e01441b80fc2841082763601042882763602843e00840ae1d80ee1d812e0232260130881d80ee1d80ae1263a00883e00661d80840ae1d80ee1d818e0232660130881d80ee1d80ae1863a036307d0380ae1d83b01d80ae0ee3b00ee3e00ae1d83701d80ae0ee3703bb0661d81b837c11e2fc0462fc2261e61e61e610604e1be3603861be3600a633c1be3f33e00661d804c28901504c23901408c3a00c828c3a004c1ab26e3a01a63a028c3df3e03010181390183c902c31d01811901803501800c01318402101806e1d83e006e1d801b30101810c3600ae33c3d828c02f3d82fc0ae3e03d82fc0ae3b102c07d03828c36022e3a01663a028c3df3e031901410c2e501918c02328c08501828101408c0172c823901418c3a031310802b3010181390183c902c31d01808e1581f81060b03e02290180701f80a61e83bb1210181450380a81f82bc31c0aa2bc3a30f10180281d80701f803c31c0aa1bc0ea3433010180350183460c734d01830e0a30ae31c1ea1ea23c2be11e05e1ee1ee1300100131e627e3f334901424321c17d0422b501804e26e0e20ee1be0af0020ee33c0ee3d42d43c31981be03f0420ee33c0ee3d43cb06e3b00663e01f80a606e3b01061983e02600161581b837c11e1bc31c0e23e02e50180ae1e60ae1ee3a01663e034c12101b32101411901810c36028901408c23901508c2890140843e010e1b81bc31c04205639c2a21e61e62261fe0132261fe0132261fe01322605a05e3e039c2a001e01a0163461cb3e62fc1021d813001505a0cb1fa0ba1fa01317a0ba1fa0ba1fa01317a0ba1fa0ba1fa01317a0ba1fa0ba1fa01317a0ba1d802e07a3ee2fc1021d817a1ba13a01323a2662db01e38e38e38e05e0462bc25c0aa16b2ee15b10e13001301b3ee26635e3eb0ae1581300113060470ae00e05a1d81bc10629b1980a600e03b0ae1ee1ee1ee1ee0ae02e0e62fc2262660e612e2663930ae00e2603e00ee1b817c3d810404c0131083d80ce3e014e1782760671683e01782763e31b00ae1ed01c01502e1b00ae20101c04e2683c310e27837026802b10e2b83702a818c02b3cc3a03483e034c3603c83cc3601882e500205a05c0d003305a05c0d020c01f3d00133902fc3300f605a0563e034c16b02e0fa0ae35e1f103703e0ce2ee0f103606e1ee1ee20e0ee05a10e1ee1e60132ba14e39c3420173ae38e04e06e2dc1503ce04b2221ce3f314e3ee39430f3d43ca3c302d01834603f2ee02f1210182c900e18c1f10372dd0182e50180a603c0ae0e604e2dc2103ce0732221ce3f314e06e0ee1bc0b623c3e60ee06e3d43ca05439304a0bc34e0130c800e2c30e100c3f502c31100801e1be2d025c0a22e60632e100838c0230f502002b3880f502038400638c2790033882050243842d90002e02e100830c38d04c10e1d80ae08c26100338c35d0130e100c0a604e2701b81fe0231fe0133480a626005610604e27031c1622490231a21300a13062690231c601621c11008e0ca1ea1bc3300e623a33010605e05a0101ee1ee1ee29039c30202f2f601f23e14238c01d00b0662fe02334c25100234c01b2f63df2fa25100c04e1300891bc17004e21c3102061bc17034c0132a034c2050141210181281b831c0aa10a1a81383e038c21103215c3d03d03e613b3e621c0d038c01f38a39c1b605b38c24100211c1100d00900900e500a31606d0271d61b603b38c07315c0900900431b61a338c03b15c0900503d50220c80e50503f502c2842440cc20500b06e30c04720c03720800100c0090223b82fe02309c17d04224500810e1763b83ee3ee0be3ee0660ae3e83b80a60ae3a82610021b60a338c04315c1101500d900a31c16201625100c37504024c1a103822d0021b602b38c38b1be3531b606b38c03b15c11011032b31c1620160a10440f31be38c3a73bb1903dc30215b09c1b60ff1b609f38c04319011c1100d03d00e500a33900c3b017c2e624500824100238c01b15037333900c2ae0003b004338c01b11032333900c3701a83631c21b60a338c03b11c1100900d01902c31b813c31c0aa1ea1ea1ea17c1a82450021b601714238c08311c11009011015031c29031c36233705c1102100f900a0ae0581b811e2dc31037e31b38d04c20501416105e35c34801334418426020501c04e2700ae1283980a61b80a61a804430c0130840c438c0471fe0331fe0230c82080532080a001403738c02708c0172041380e00cc17f31c09820c0ff00c0bb2f60a710631c21031c0a630206f2082fc01c3dc2763f31382d031c0982220130482f602f1063e60b601b21c29000627602f2f602728c0132361680731fe01b1fe38f10c37b09c2e201f3d03532d034333c0a00141870e008c17738c1270cc15700c01f20c1371b81fe04b2dc04e31031001009014e1b31fe03304e2dc1503103b31fe02b04e2dc1103cb04e2dc15031036b3f502c0ee04e2700ee2ee07b17833c0cc23d01c0cc24d01d2d601b35c09023c14e0e018d01c23c24d01c2d601b19c21007c18d02c18d01c03c24d01c2d601b01c21013c18901c07c24d01c2d601b19c2100fc18901c0bc24d01c2d60130902fc18d02c0ae20101c00e1a101c17c24d01c2d601b15c0900bc18d02c1a101c2bc24d01c2d601b25c0902bc14e1a101c13c24d01c2d601b09c21003c18d02c1a101c27c24d01c2d601b35c21018902c1a101c0fc24d01c2d601b29c2100fc14e0ae1ed01c1a013811e17e0bf3041b829c1e201330817e05717e07b26d04c1bc18d02c27c02324904c17c14e06e3fd02a1382a02be26000e2fc39c10224904c28c02314c01704e1a20971a20f71a213f1a207f1a20df1a21371a206f1a20d71a211f06b07c26904c18902c24104c17c18d02c26d04c0bc0ab17c26904c1bc18d02c24104c33c14e05b17c18d02c24104c37c26904c1bc14e19c0b02fe02311019c14227837026806e1f901c04e0dc38c01305010e1b829c1e21e21e20330ae01c1100ae29c1e202b0ae11c05010e00c01f20c0871b813c31c2ea02b0ae0dc2100ae2cc02b04e11c21014e1f901c2c404e01c2cc01b22203b0a00d40230e021c0500e004c01b19c1101e101c1380ee0a02e03201b83d83e00e00ae1283980a61b80a61a804404e2ae01c39039010e2783b026818434428b27c1ee1ee14e3e020c0173201b81fe15f1fe10f1fe07736502c39c0b02fc0a21581f80a63e61020ee08b13000835902c0861210182dd0182e501806639c2020661580b313000235902c08612101838b13000a35902c0ae33c0fe1f81060b028504c1581983561772bd0181be0df3421470ee33c0ee3d42d43bb0a61d81be0472e20e70ee33c0ee3d43c306e3020a70701980ae0430ee0ae3020670ae19807013d01839c09831c22a39c05825100239c3023e328c36024c1a103839c13000105825100c04e0701f80461e82882443e018c01f1883e01843e01f803c10601604e2700383e01300fe3db1300ff3eb14d01814d01814d0180cb1790180b33f502c04e3683b805a3a82e601f1300fe16901417b24c1a10381f827c1060f822d0021a10381133f502c2e60673e902c24430c0e720c0df3ed0082840fb3cc03308100028c01714b06e2e100806e0c502225100c1a01390182482450022042843c503c2e63272ee3d72042610023f502c20c05730c0d72082842e60090232f101224500828436b2842690442e020502404621c0182663fb20c38d04d2a310c0c71480b328c3df1480060b012901401c1620a33ea3dc3e334c19d02e3e63e621c29031616328c01f14435b10c19f3431a20141172d402714c01717e3d43d408e1aa0ee23c0dc3ca1bc0ae0ee35c11e2a035a09f00e0ae06e06334c29103628c01b10c1a72fa2510022be2440f03db3423771a63fa3e302609b05c3ea08e0b02a009c38a38a38a08600631c2d602b18a37b08a0060ae2fc0ae12601c35e02f1a63ee38a3db0a606e11904035422d00229309c0a22a20a22cb28424828c0d713501414402e35c22210209c1d80462701b80aa0a61a80a60aa1d806a10835a30f10406a2f32fa3130ee2dc1d00ee33e2b310c2a702e31b02e07a15804603e05e1d820625e01329e00e1d82dc3dc38e01312e2623f33543cb1980ae1581982fe01b1663ce0ae35c34a0bf0ee0ae35c10e1e606b23a05b0c62262220de06e2fa36004e01e3e00c63c306e36334234f2663ea3e328501e02e07a15804603e2fa0fb1d824625e01329e1d805e0ae06e32e02b1d83ee2661d835c04e01322218e3f312e3ee3d42d43d30ae1980e903639c17d04234c04b2be34c03b36900c00104017b0480f90183790140350180a101810c0332cc01f0c40130c814503830900e05e34c36002d01818403b3010180750180350180a10182fd00e00814505634c08b36900c15d03414503811904038b00e35c16215d0343c30083d10143890543ad05c14503800c27b3e034c03336900c06103431b3d10143390543ad05c14503827b3d101433905418c36505d13901817905832905c12101813101817901835105c2c434b1b813c31c26a0a304a0931761761761761b81bc0b61f603c34c31905b06b1b813c31c22a17c3bb1761761b80fc0b607c1a82450021a90180f10182f901418b0ae2a60ae2ae3e01a90180f101807d03811b1a901812d0382062ee2450083d902c12101a0f10182cd0140b01d80701f80e61e803c1060163d902c2cd0141210182930f10182d501406e1d808e15804e2700380700780280b80681f810e11c3ca3ca3c615c10a0ae1e806e1983e008e1580780a804e2700380680b00281f810e11c3e63ea3ea1063530500e31e201f0d00c31d00b302d01834602f10e13004130e21d01a0ae1ee1ee39c1e235f1e233f3d031c26231c2a210a1b80fc0aa07c1a801a17a17a17a14d01813101807a1ba3d314503812101a3010181d50140fb1a90140e31480481d50140231481a901415d01c0cc09314c01b10c05b04c02f28408501802b3190142390142c42c900e14c3e337b00801b00814802d01806634d0180ae14c0131662c601f30e01b22903a1bc11a2a903810b01a34601f2ee04b1a901417a0cc3e31ba1d50141390181a103800604e0ba03c3e00c400c2f103900c2dd03822901807a1ba3ab22500204802d01834606f2ee0b334d0180ae36e01704804c01324e0061b901808615800604e28901404c07d0383e017617617617604e0b61f628403c0ee1b810e13c09c10207e0ae1a806e37e25100d3b50442050242d90001b810e17c11e0ae1a81a903219104404c1790433750401580861210181d80661390180ba07c1060b104409310904c2be01f19104c2fe04304b10904c01b19104c2ee2450080cd03811b10904c38319104c2ee3ab2be35710904c01b19104c2ee36736b0c819104404c0271300103061d100a30d02207504424c1a103822d0020750442290203010182290440ad0003a319104404c0473e902219104404c05102617904230101822904424100204807504434c08f04c08501904c3b50142290440350183460272ee24500835310e04e04c0172be35c0500010400062290442f638737301a2ee01f3460430c41d50140cc3c317a3b30ba03c3e03b810e3f83ce0be3ce3ce2760130563e80ae3a80ae3e002e07a15804603e05e1d831c3d41762363543e30ee2ee16b1d806e2ee14b3260871d806e3263df0ae1d830e0231d80ae02b1d80ae1d806e19e35e05b28e11e32603b1d82fc1d806e1a606e32604b1663ce0be11e3d42d43c304e0ae1980ee12e2762762760000bd0362c42fa01704e2a035c2f602b2862f601f2863e01f601f04e03304a26a0562c83d43d43e001c04e0042043042c426026e02e3d42362d43eb11c3902902903102901bc0ae01c18434421902434c02900318c02f30c3602d900004e27026026e2281f81bc1301512a603c1e80600001b837c11e01a2600ae10e0fc0fa0a610605a1bc11a05a21a17e3f32dc0901fa11a0131fa1fa1fa15a27e3db05e0ba1fa1fa1fa2bc10604623c1fa11a1fa21a1fa21a2fc11e3e902c0562e601f1300fd0a60da11a07c2be21e02f23e01f23e0131a60fc0a631c1a21a23061790421300e03063a03d323d0400860c62700380ee22627003802333c3ae0fe1be3e31060160ba11a31c07c27e05f00239c27e03f00201b3d402227e3eb18104434c3a02a03460af08e10e16e1ae36e07f35e01b17e05b35601b17603b06e35c2e23602ee3a015c17d0421300fe27037810e3b804627003c0ae2d30b01581f80ee23d04006e1980ae0a039c0e039c04b0ee3dc0a03dc0e00be3ee2fc0ee27e3b30ee1580ce07c0fe1980ee0232d40273dc23e3e32701580380b22f00a01982fe0532dc3dc23e3f32262700380ea2f004e2700ce3e004407504426034c05f0350183460130480a62ee0130483e005e0062f601304e2e605b2662e63af2fc13000a01314627e3f305e04637c1463e01581300fe2703b803c0a61061bc3a819836804e2701983e000404e2701b81fe3b50461fe3eb28c3602a00b010e31c0980563c60ae01e15835c05e3d41a63f33140672f60c726601b0060c32140173d423e3c319805e31c2f601328a09c10e3ea3ea3ea10821c09300638e2263f302e08a06e12e35a05f35e04f2fa32f35e05f11e2601aa3e000a34e3c73d406e35b23e3d438e39b2c42601b82bc05a33c1061f805a05e0ee1b81fe19328c0132c80c418c0130c834408418420501402d0182842cc0132882c418c0130081840cc0131880e620501c0e63a90180ee20501c1b813c0560ae0233ae33c0fe1a63e30ee2ce0cf0931fe34504b1fe26d04b0b01a603f3ce0ee33c0ee0fe3cb2c603f0e039c0a011c2f20132c827c10e1b815c1e21a31fe3f71fe0c71fe0d71bc31c04205639c2a22261061bc31c1661ca01318b13000a3060172c80a60fb35501810609335501806e2661ee10e1ee14e18d02c18d02c38e38e06606e1661b813c2eb28c0d713000a2cc01309b34e0671b813c31c2ea02713000204b1300010332dc3d42663423eb39c05801e1be3e00b01a60c711e1ee3ce0e02dc0a035c3920ae1f215e0ee15833c1fe15e1981ee33c0ae06603a3432c603f0e039c0a015c2f20132c802e39c1ee10e3dc0423d41ee1ee1ee33c0e20c20ae3dc1943930ce1bb0b01a610711e1ee1ee1ee3ce0e02dc0a035c3920ae1f21f21f215e0ee15833c1fe1fe1fe15e1981ee1ee1ee33c0ae06603a3032c603f0e039c0a021c2f20132c800e25c1e61e61e60131623d42d43db0ae02611104a0ee06e1d800e04e39c2900043890540931210180ee1b81fe3871fe1171fe02f0ee1e50140230ee1dd01413901834604f2ee03f1b815c1e201b10103239c09831c26a10a13000230a3b70aa34902e0ee1d501432b34c0e70f901810c06b28101408c07318804e23a18c06b2a02be3e004837901403501834639f2ee38f2a03e036900c2be00104334c04730101802e1d804e1d82d300e39b35101800e3a90182ba17c29c2d00dc2d010e1b833c19c10215c0421ea09c3ca1ea05c3ca1ea01c3ca1ea15c10a0ae30900606e05304e13000830c3a013000c3e014e04e13000830c3603bb0861580ee1d80ee0ae1e60ae1ee0131660ae1e60ae1ee0131661d81461d80ae12e0132261e60ae1ee0131660ae0ee19805a0462fc0ee12e0132260ae3e02dc29002e04400611e2601be04304c06f0482dc25011e0ba2fc0ee28504c0ee1d838b0ee3e00ee04e2702dc0d01100903100102d001031026804e25c2100103d02102d00100902a80ee0303e000000000028c1010322601b81fe0131fe05504e10c0d72dc25001c1620333540273dc27e3d314c03b37e0371a23d414402b1be0023543070b027903200609c34a0471043d902c1b810a25100205c34a02709c00201338a31d0322603e60163860663e902c2e61d100a1583f82e601f1301fc1061982dc1d031c36a01f08803c23e0fe0a610605627003801e17e1b635601b23c3db06a36a08b23c17e33e3df06608c03304c2b70480842cb0161761a62c30be1bc0f60660840443e01a031c11019c0503200132781ee2682a80862d900004e05c09026e1073cc3eb13034020605a1bc33010622003c05636609706e16613002830630f04e26e11c05019010e01c21102409d00206604e2a02262601a63e303c04b04e22622623c02304e3e304e25c0f017d04238d04c0b012804401905406e2a900c0ae0f019836e35f1a021c3101062260e613001827c0ba02323a37a0333301463db1263cb18634628704801905406e0b01ce04e23a1301f32a636e2472a900c10e19836e21704e27013807004e26e2682a83cc3a00840810021a02a900c0f00f01d81d80d80d83d83d80ee06e2a900c1ce34e2f105315804e1300072700ee03814e0ae04c0a712e0ae1d82f004e0381d82f01300e00ae0ee3663a006e26634b05633b18e0003630090201f81bc2e604713010c03c1e81bc1e61e63c81dc0232663e33e02e500020504202d01813901818c0130481841090180210180e50183ee3ee31c37c0aa02e0ae0ee1581b837c35c2be1e23fb2a21850590ee2290581581f80bc05614606e07814e1980ee0ae18c36505d00c02704c3b102d3a50543ad05c2cc03905b1450383250360a004435c01e01a03e03a0e029c0aa0bc0e61d80ee0700ae1bc01c04b12e0132260ae1d81461d80ae2623bb0ee0f03b233c0fe0ae33c11e0ae0f00ee33c11e2fc3c63dc19436b0a004c04f0480ae1d80ba0a20e001c3030ae3e02490540ae2e601f34e0132c80ee0f00f237c19c06a0ee37c0ae37c0ee3e013901806e1d802e01e01a0e039c0a005c03223c35c0f20ae23c0b20ae0ee23c11237c01c3ca3ca0f00ee0f01581f805e05a1d80ae1d830606f36602f1d80ae32e04f0ad0001390181f10361d80ae0a035c0e019c0440132220ae1d81c605f1d80ae18e3c32663b322612e0ae1d81463d421404304c0df0480dc0a00ba0a21d80ee0f00a03e639c2fc0ee2fc1020c20ee33c0be2fc35c3f20e00f00ee2a30a01d800c3602ee01f3460130c81d80860ae03c0ae27c05629c0aa3e01581b837c0e005c0a035c0f219839c06e0ee01b1f505817e3eb35c3f239c0ae01b2290581fe3eb0ae1f50580ae0c33ae33c0fe2fc0a233c39218c3a00e01a20a03e01f20ae1ee0131720ae0ee1ee01316e0ee3e01300040e604e22e03b2a01ee1ee1ee1ee2601863cb1262a00131ee1a63f30062a00c90341300121463e016804e13001215835c2101d02501900102500d00100900900900102103e01a838d04c2050140b02fa15505e2f60131482fe01318802e0fa10e04e13002b1bc13001316817830605f23e2c905814c07103514c16d0343a326001a01315a27e3f30ba14c01329a11a05a23a23a23a2a02660ee15804e35c22205b26019a2a01ee1ee1ee2fe01b1663ce3263af0ee0ae00e1681d80710341981bc0ba05a0fc32904c3ce15817800e0ba1300101bc15a0dc1980131ba1581ea3eb1980ae02e08612a03323a0ae04e2100ae0ae04603c00610c0e50181310180fa1a103811a14415a01b14829a04605e00603c10c02714c07501922d0021a10383e302d01818c0131480083d10140043460130480ae04e0680a80e81e813019030e0170481b82dc31019c0903d01a80ae1680661d83460272ee31905e04c1773a901801e09c04b3ce2fc39c0a233c17e09c38a34a3bf0ae2fc0ae2ad0580ce22902017810605e26013002b01323e1c63f316814625905917827e0772c90580710343cb04e2a023a23614c07b2b606f0ae1580ad00001e0ee14c16d03514c07103418c01b2be0002dd03422d0021681b823c31c0aa10a37c1a81783e01b823c1060163d32ae0ae2ae0ae0ee01c2aa0ee28c36022e3a016e3a00ee22a0ee3e00a101810c3602cc3a00661d818c0272cd01403328c01726e2f90140661d83e0";

    private static final short[] ROM_16C = decodeRom(ROM_16C_HEX);

    private static short[] decodeRom(String hex) {
        int len = hex.length() / 3;
        short[] rom = new short[len];
        for (int i = 0, j = 0; i < len; i++, j += 3) {
            int b0 = Character.digit(hex.charAt(j), 16);
            int b1 = Character.digit(hex.charAt(j + 1), 16);
            int b2 = Character.digit(hex.charAt(j + 2), 16);
            rom[i] = (short) ((b0 << 8) | (b1 << 4) | b2);
        }
        return rom;
    }

    private static final int[] kLcdMapA = {
        6, 2048, 4, 2048, 6, 512, 4, 256, 6, 4096,
        6, 8192, 6, 64, 4, 64, 6, 32, 4, 32,
        6, 16, 4, 8, 2, 2, 4, 4, 0, 2,
        0, 4, 2, 4, 2, 8, 2, 16, 4, 16,
        0, 16, 0, 8, 2, 32, 0, 32, 2, 512,
        4, 512, 0, 512, 0, 256, 2, 1024, 0, 1024,
        6, 1024, 4, 1024, 6, 4, 6, 8, 2, 2048,
        4, 4096, 0, 2048, 0, 4096, 2, 4096, 2, 8192,
        6, 2, 4, 2, 2, 64, 4, 128, 0, 64,
        0, 128, 2, 128, 2, 256, 6, 128, 6, 256,
    };

    private static final int[] kLcdMapB = {
        6, 65536, 4, 65536, 2, 16384, 4, 16384, 0, 16384,
        0, 8192, 2, 32768, 0, 32768, 6, 16384, 4, 8192,
        6, 32768, 4, 32768, 2, 65536, 4, 131072, 0, 65536,
        0, 131072, 2, 131072, 2, 262144, 6, 131072, 6, 262144,
        2, 524288, 4, 524288, 0, 524288, 0, 262144, 2, 1048576,
        0, 1048576, 6, 2097152, 4, 2097152, 6, 4194304, 6, 8388608,
        6, 1048576, 4, 1048576, 6, 524288, 4, 262144, 6, 16777216,
        4, 8388608, 6, 33554432, 4, 33554432, 2, 2097152, 4, 4194304,
        0, 2097152, 0, 4194304, 2, 4194304, 2, 8388608, 2, 16777216,
        4, 16777216, 0, 16777216, 0, 8388608, 2, 33554432, 0, 33554432,
    };

    private static final int[] keycodesFromRowColCode = {
        0x13, 0x33, 0x73, 0xc3, 0x83, 0x82, 0xc2, 0x72, 0x32, 0x12, 0x10, 0x30, 0x70, 0xc0, 0x80, 0x87,
        0xc7, 0x77, 0x37, 0x17, 0x11, 0x31, 0x71, 0xc1, 0x81, 0x84, 0xc4, 0x74, 0x34, 0x14, 0x18, 0x38,
        0x78, 0xc8, 0x88, 0x00, 0xc5, 0x75, 0x35, 0x15,
    };

    private static final int[] kNutBitMap = {
        0x03, 0x04, 0x05, 0x0a, 0x08, 0x06, 0x0b, 0xff,
        0x02, 0x09, 0x07, 0x0d, 0x01, 0x0c, 0x00, 0xff
    };

    private static final int[] kNutRamBank = {
        0x00, 0x01, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06,
        0x07, 0x08, 0x09, 0x0a, 0x0b, 0x0c, 0x0d, 0x0e
    };

    private static final String[] kSegPatterns = {
        "0000000", "1110111", "0010010", "1011101",
        "1011011", "0111010", "1101011", "1101111",
        "1010010", "1111111", "1111011", "1111110",
        "0101111", "1100101", "0011111", "1101101",
        "1101100", "0111110", "0100101", "0001111",
        "1100000", "1111011", "1111100", "0010000",
        "1110000", "0111000", "0110111", "0001101",
        "0001100", "0001000", "0101110", "0000111"
    };

    private static final char[] kSegChars = {
        ' ', '0', '1', '2', '3', '4', '5', '6',
        '7', '8', '9', 'A', 'b', 'C', 'd', 'E',
        'F', 'H', 'L', 'o', 'R', 'G', 'P', 'I',
        'N', 'U', 'V', 'c', 'r', '-', 'h', 'v'
    };

    private static final int[] table_LCD = {
        -1, 1, 0, 10, 11, 12, 21, 20, 30, 31,
        32, 41, 40, 50, 51, 52, 61, 60, 70, 71,
        72, 81, 80, 90, 91, 92, -1, 4, 3, 2,
        14, 13, 24, 23, 22, 34, 33, 44, 43, 42,
        54, 53, 64, 63, 62, 74, 73, 84, 83, 82,
        94, 93, -1, 6, 5, 16, 15, 18, 26, 25,
        36, 35, 38, 46, 45, 56, 55, 58, 66, 65,
        76, 75, 78, 86, 85, 96, 95, 98, 19, 9,
        7, 8, 29, 17, 39, 27, 28, 49, 37, 59,
        47, 48, 69, 57, 79, 67, 68, 89, 77, 99,
        87, 88, 100, 97,
    };

    private final NutModel model;
    private final short[] rom;
    private final String stateFilePath;
    private final VoyagerEngine.Callback callback;

    private final byte[] g_calcBytes = new byte[2048];
    private final ByteBuffer g_calc = ByteBuffer.wrap(g_calcBytes).order(ByteOrder.LITTLE_ENDIAN);
    private final long[] LcdData = new long[10];
    private boolean alwaysupdate = false;
    private int scron = 1;
    private static final long KEY_HOLD_IMMEDIATE_RELEASE_MS = 250L;
    private static final long KEY_TAP_PREVIEW_MS = 1000L;

    private final char[] digits = new char[120];
    private long s_prev_lcd_a = 0;
    private long s_prev_lcd_b = 0;
    private String g_ResultStub = "";
    private volatile String g_StatusIndicators = "00000000000";
    private int isFileRead = 0;
    private int StillBlinking = 0;
    private final Object keyLock = new Object();
    private volatile long System_ = 0;
    private int s_key_unk0 = 0;
    private int s_key_unk1 = 0;
    private int s_key_head = 0;
    private int s_key_tail = 0;
    private final byte[] s_key_buf = new byte[16];
    private int s_rs232_port = 0;
    private long temporaryDisplayDelayMs = 1500L;
    private long holdDisplayStartMs = 0L;

    @Override
    public void setTemporaryDisplayDelayMs(long delayMs) {
        this.temporaryDisplayDelayMs = Math.max(0L, delayMs);
    }

    @Override
    public String getStatusIndicators() {
        return this.g_StatusIndicators;
    }

    public NutEmulator(NutModel model, VoyagerEngine.Callback callback) {
        this(model, "/data/data/org.liberty.android.classiccalc/calc16", callback);
    }

    public NutEmulator(NutModel model, String stateFilePath, VoyagerEngine.Callback callback) {
        if (model != NutModel.CC_16C) {
            throw new IllegalArgumentException("Unsupported NutModel: " + model);
        }
        this.model = model;
        this.rom = ROM_16C;
        this.stateFilePath = stateFilePath;
        this.callback = callback;
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 11; j++) {
                digits[i * 12 + j] = '0';
            }
            digits[i * 12 + 11] = '\0';
        }
    }

    private static long dcbAddAdjust(long bcdA, long bcdB) {
        long res = 0L;
        int carry = 0;
        for (int shift = 0; shift < 60; shift += 4) {
            int x = (int) ((bcdA >>> shift) & 0xfL);
            int y = (int) ((bcdB >>> shift) & 0xfL);
            int s = x + y + carry;
            if (s > 9) {
                s += 6;
                carry = 1;
            } else {
                carry = 0;
            }
            res |= ((long) (s & 0xf)) << shift;
        }
        return res;
    }

    private static long dcbSubAdjust(long bcdSubtrahend, long bcdMinuend) {
        long res = 0L;
        int borrow = 0;
        for (int shift = 0; shift < 60; shift += 4) {
            int x = (int) ((bcdMinuend >>> shift) & 0xfL);
            int y = (int) ((bcdSubtrahend >>> shift) & 0xfL);
            int diff = x - y - borrow;
            if (diff < 0) {
                diff += 10;
                borrow = 1;
            } else {
                borrow = 0;
            }
            res |= ((long) (diff & 0xf)) << shift;
        }
        return res;
    }

    private void updatescreen() {
        if (g_calc.get(0x61) != 0) {
            LcdData[1] = 0;
            LcdData[0] = 0;
            LcdData[3] = 0;
            LcdData[2] = 0;
            s_prev_lcd_a = 0xffffffffffffffffL;
            UpdateScreenContent();
            return;
        }
        long lcdBitsA = g_calc.getLong(0xb0) >>> 6;
        long lcdBitsB = g_calc.getLong(0xb8) >>> 6;
        if ((s_prev_lcd_a != lcdBitsA) || (s_prev_lcd_b != lcdBitsB)) {
            s_prev_lcd_a = lcdBitsA;
            s_prev_lcd_b = lcdBitsB;
            for (int i = 0; i < 100; i += 2) {
                int lcdIdx = kLcdMapA[i] >> 1;
                long bitMask = kLcdMapA[i + 1] & 0xffffffffL;
                if ((lcdBitsA & 1L) == 0) {
                    LcdData[lcdIdx] &= ~bitMask;
                } else {
                    LcdData[lcdIdx] |= bitMask;
                }
                lcdBitsA >>>= 1;
            }
            for (int i = 0; i < 100; i += 2) {
                int lcdIdx = kLcdMapB[i] >> 1;
                long bitMask = kLcdMapB[i + 1] & 0xffffffffL;
                if ((lcdBitsB & 1L) == 0) {
                    LcdData[lcdIdx] &= ~bitMask;
                } else {
                    LcdData[lcdIdx] |= bitMask;
                }
                lcdBitsB >>>= 1;
            }
        }
        if (g_calc.get(0x7ea) != 0) {
            LcdData[3] |= 1L;
        } else {
            LcdData[3] &= ~1L;
        }
        WindowsBlink(g_calc.get(99) != 0);
        UpdateScreenContent();
    }

    private void init() {
        Arrays.fill(g_calcBytes, (byte) 0);
        g_calc.put(99, (byte) 0);
        g_calc.putShort(0x7ea, (short) 0);
        g_calc.putLong(0x30, 0x28L);
        g_calc.putShort(0x60, (short) 0x0101);
        g_calc.putLong(0x7f0, 0x12bc67d9fe3954afL);
        g_calc.putLong(0x48, 0L);
        g_calc.putLong(0x40, 0L);
        g_calc.putLong(0x58, 0L);
        g_calc.putLong(0x50, 0L);
        execute();
        KeyboardBufferClear();
        execute();
        updatescreen();
    }

    private void convertNumberToString() {
        StringBuilder out = new StringBuilder(40);
        char[] status = new char[11];

        for (int i = 0; i < 10; i++) {
            String seg7 = new String(digits, i * 12, 7);
            char matched = '-';
            for (int k = 0; k < kSegPatterns.length; k++) {
                if (seg7.equals(kSegPatterns[k])) {
                    matched = kSegChars[k];
                    break;
                }
            }
            out.append(matched);

            if (digits[i * 12 + 8] == '1') {
                out.append((digits[i * 12 + 7] == '1') ? ',' : '.');
            }
            status[i] = digits[i * 12 + 9];
        }
        status[10] = digits[9 * 12 + 10];
        g_StatusIndicators = new String(status);
        g_ResultStub = out.toString();
    }

    private void UpdateScreenContent() {
        int[] active_segs = new int[100];
        for (int i = 0; i < 10; i++) {
            for (int j = 0; j < 11; j++) {
                digits[i * 12 + j] = '0';
            }
            digits[i * 12 + 11] = '\0';
        }
        if (scron != 0) {
            int count = 0;
            for (int w = 0; w < 4; w++) {
                long word = LcdData[w];
                for (int bit = 0; bit < 26; bit++) {
                    if ((word & (1L << bit)) != 0) {
                        active_segs[count++] = table_LCD[w * 26 + bit];
                    }
                }
            }
            for (int i = 0; i < count; i++) {
                int code = active_segs[i];
                if (code < 0) continue;
                int row, col;
                if (code == 100) {
                    row = 9;
                    col = 10;
                } else {
                    row = code / 10;
                    col = code % 10;
                }
                digits[row * 12 + col] = '1';
            }
        }
        convertNumberToString();
        String buf = g_ResultStub + g_StatusIndicators;
        if (callback != null) {
            callback.updateLcd(buf);
        }
    }

    private void WindowsBlink(boolean arg) {
        if ((StillBlinking != 0) != arg) {
            StillBlinking = arg ? 1 : 0;
            if (!arg) {
                scron = 1;
            }
        }
    }

    private boolean KeyBuffEmpty() {
        synchronized (keyLock) {
            return s_key_head == s_key_tail;
        }
    }

    private void KeyboardBufferClear() {
        synchronized (keyLock) {
            s_key_tail = 0;
            s_key_head = 0;
        }
    }

    private long KeyBuffGetKey() {
        final long key;
        synchronized (keyLock) {
            if (s_key_head == s_key_tail) {
                return 0xffffffffL;
            }
            key = s_key_buf[s_key_head] & 0xffL;
            s_key_head = (s_key_head == 15) ? 0 : (s_key_head + 1);
        }
        holdDisplayStartMs = 0L;
        handleKeyBuffer(1);
        return key;
    }

    private void AddKeyInBuffer(int arg) {
        synchronized (keyLock) {
            if (((s_key_head - 1) != s_key_tail) && (s_key_head != 0 || s_key_tail != 16)) {
                int next = (s_key_tail == 15) ? 0 : (s_key_tail + 1);
                s_key_buf[s_key_tail] = (byte) arg;
                s_key_tail = next;
            }
        }
    }

    private void initKeyBuffer() {
        synchronized (keyLock) {
            System_ = 0;
            s_key_tail = 0;
            s_key_head = 0;
            s_key_unk0 = 0xff;
            s_key_unk1 = 0;
            s_rs232_port = 0;
        }
        holdDisplayStartMs = 0L;
    }

    private static long KeyCodeToKeyMap(int arg) {
        if (Integer.compareUnsigned(arg, 0x28) < 0) {
            return 1L << (arg & 0x3f);
        }
        return 0L;
    }

    private void handleKeyBuffer(int arg) {
        if (callback != null) {
            callback.handleKeybuffer(arg);
        }
    }

    private int getPqOffset() {
        return (g_calc.getLong(0x30) == 0x2cL) ? 0x2c : 0x28;
    }

    public void keyPressed(int keyCode, boolean isKeyUp) {
        long lcdBitsB = KeyCodeToKeyMap(keyCode);
        synchronized (keyLock) {
            if (isKeyUp) {
                System_ &= ~lcdBitsB;
                return;
            }
            System_ |= lcdBitsB;
            if (((s_key_head - 1) != s_key_tail) && (s_key_head != 0 || s_key_tail != 16)) {
                int next = (s_key_tail == 15) ? 0 : (s_key_tail + 1);
                s_key_buf[s_key_tail] = (byte) keyCode;
                s_key_tail = next;
            }
        }
    }

    public String testKeyPressed() {
        return "NO FILE00000000000";
    }

    public String resetCalc() {
        g_StatusIndicators = "00000000000";
        init();
        updatescreen();

        long lcdBitsA = KeyCodeToKeyMap(0x1e);
        System_ |= lcdBitsA;
        AddKeyInBuffer(0x1e);
        System_ &= ~KeyCodeToKeyMap(0x1e);
        execute();
        updatescreen();

        lcdBitsA = KeyCodeToKeyMap(0x18);
        System_ |= lcdBitsA;
        AddKeyInBuffer(0x18);
        System_ &= ~KeyCodeToKeyMap(0x18);
        execute();
        updatescreen();

        return g_ResultStub + g_StatusIndicators;
    }

    public String executeCalc() {
        execute();
        updatescreen();
        return g_ResultStub + g_StatusIndicators;
    }

    public String swapDecimalSep() {
        g_calc.putLong(152, g_calc.getLong(152) ^ 0x0000000080000000L);
        long onBit = KeyCodeToKeyMap(0x1e);
        if (g_calc.get(0x61) == 0) {
            System_ |= onBit;
            AddKeyInBuffer(0x1e);
            System_ &= ~onBit;
            execute();
        }
        System_ |= onBit;
        AddKeyInBuffer(0x1e);
        System_ &= ~onBit;
        execute();
        updatescreen();
        return g_ResultStub + g_StatusIndicators;
    }

    public String restoreCalcData() {
        g_StatusIndicators = "00000000000";
        initKeyBuffer();
        init();
        File file = new File(stateFilePath);
        boolean loaded = false;
        if (file.exists() && file.isFile()) {
            try (FileInputStream fis = new FileInputStream(file)) {
                int read = 0;
                while (read < 0x800) {
                    int n = fis.read(g_calcBytes, read, 0x800 - read);
                    if (n <= 0) break;
                    read += n;
                }
                isFileRead = 1;
                g_calc.putLong(0x30, 0x28L);
                g_calc.putLong(0x48, 0L);
                g_calc.putLong(0x40, 0L);
                g_calc.putLong(0x58, 0L);
                g_calc.putLong(0x50, 0L);
                loaded = true;
            } catch (IOException ignored) {
            }
        }
        if (!loaded) {
            long lcdBitsA = KeyCodeToKeyMap(0x1e);
            System_ |= lcdBitsA;
            AddKeyInBuffer(0x1e);
            System_ &= ~KeyCodeToKeyMap(0x1e);
            execute();
            updatescreen();

            lcdBitsA = KeyCodeToKeyMap(0x18);
            System_ |= lcdBitsA;
            AddKeyInBuffer(0x18);
            System_ &= ~KeyCodeToKeyMap(0x18);
            execute();
            updatescreen();
        }
        updatescreen();
        return g_ResultStub + g_StatusIndicators;
    }

    public int saveCalcData() {
        File file = new File(stateFilePath);
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(g_calcBytes, 0, 0x800);
        } catch (IOException ignored) {
        }
        return 0;
    }

    public NutModel getModel() {
        return model;
    }

    public byte[] exportStateBytes() {
        return Arrays.copyOf(g_calcBytes, 0x800);
    }

    public String importStateBytes(byte[] snapshot) {
        if (snapshot == null || snapshot.length < 0x800) {
            throw new IllegalArgumentException("Invalid NutEmulator state snapshot");
        }
        g_StatusIndicators = "00000000000";
        initKeyBuffer();
        s_prev_lcd_a = 0xffffffffffffffffL;
        s_prev_lcd_b = 0xffffffffffffffffL;
        System.arraycopy(snapshot, 0, g_calcBytes, 0, 0x800);
        isFileRead = 1;
        g_calc.putLong(0x30, 0x28L);
        g_calc.putLong(0x48, 0L);
        g_calc.putLong(0x40, 0L);
        g_calc.putLong(0x58, 0L);
        g_calc.putLong(0x50, 0L);
        updatescreen();
        return g_ResultStub + g_StatusIndicators;
    }

    private void execute() {
        byte[] fieldShifts = new byte[8];
        long[] fieldMasks = new long[8];

        fieldMasks[1] = 0xfffL;
        fieldMasks[3] = 0xffffffffffffffL;
        fieldMasks[5] = 0x0000000000000f00L;
        fieldMasks[6] = 0x000ffffffffff000L;
        fieldMasks[7] = 0x00f0000000000000L;
        fieldShifts[1] = 0;
        fieldShifts[3] = 0;
        fieldShifts[5] = 0x08;
        fieldShifts[6] = 0x0c;
        fieldShifts[7] = 0x34;

        g_calc.put(0x60, (byte) 1);
        int carry = g_calc.getInt(0x28) * 4;
        long ptBitShift = carry & 0xffffffffL;
        long ptNibbleMask = 0xfL << ((int) ptBitShift & 0x3f);
        g_calc.putInt(0x3c, 0);
        g_calc.putShort(0x7e8, (short) 0);
        g_calc.putLong(0x30, 0x28L);
        fieldShifts[0] = (byte) carry;
        fieldMasks[0] = ptNibbleMask;
        fieldMasks[2] = ~(0xffffffffffffffL << ((carry + 4) & 0x3f)) & 0xffffffffffffffL;
        fieldShifts[2] = 0;
        long wpMask = (~0L) << ((int) ptBitShift & 0x3f);
        if (Integer.compareUnsigned(g_calc.getInt(0x28), g_calc.getInt(0x2c)) <= 0) {
            wpMask &= ~((~0L) << ((g_calc.getInt(0x2c) * 4 + 4) & 0x3f));
        }
        fieldShifts[4] = (byte) carry;
        fieldMasks[4] = wpMask & 0xffffffffffffffL;
        g_calc.put(99, (byte) 0);
        holdDisplayStartMs = 0L;
        int nextPc = 0;
        carry = (g_calc.get(0x61) != 0) ? 1 : 0;

        int prevCarry;
        int pc;
        int pcPlus1;
        int opcode;
        int opType;
        long fieldMask;
        long regValA;
        long regValB;
        long regResult;

        mainLoop:
        while (true) {
            while (true) {
                prevCarry = carry;
                pc = nextPc;
                pcPlus1 = pc + 1;
                opcode = rom[pc] & 0xffff;
                opType = opcode & 3;
                if (opType != 1) break;
                opType = rom[pc + 1] & 0xffff;
                nextPc = pc + 2;
                carry = 0;
                if (prevCarry == (opType & 1)) {
                    if (((opType >>> 1) & 1) == 0) {
                        carry = g_calc.getInt(0x3c);
                        g_calc.putLong(0x40 + (carry & 3) * 8, pc + 2);
                        g_calc.putInt(0x3c, (carry + 1) & 3);
                    }
                    nextPc = (opType & 0xfffc) * 0x40 + (opcode >>> 2);
                    carry = 0;
                }
            }
            nextPc = pcPlus1;
            if (opType != 2) {
                if (opType != 3) {
                    carry = 0;
                    int regIdx;
                    int nibbleIdx;
                    switch ((opcode >>> 2) & 0xf) {
                    case 1:
                        if ((opcode >>> 6) == 0xf) {
                            carry = 0xff00;
                        } else {
                            carry = ~(1 << (kNutBitMap[opcode >>> 6] & 0x1f));
                        }
                        g_calc.putInt(100, g_calc.getInt(100) & carry);
                        carry = 0;
                        continue mainLoop;
                    case 2:
                        carry = 0;
                        if ((opcode >>> 6) != 0xf) {
                            g_calc.putInt(100, g_calc.getInt(100) | (1 << (kNutBitMap[opcode >>> 6] & 0x1f)));
                        }
                        continue mainLoop;
                    case 3:
                        if ((opcode >>> 6) == 0xf) {
                            boolean isHoldCheck =
                                    pc == 0x00b7 || pc == 0x078a;
                            if (isHoldCheck) {
                                if (System_ != 0 && KeyBuffEmpty()) {
                                    if (holdDisplayStartMs == 0L) {
                                        holdDisplayStartMs = System.currentTimeMillis();
                                    }
                                    updatescreen();
                                    try {
                                        Thread.sleep(g_calc.get(0x61) == 0 ? 15L : 2L);
                                    } catch (InterruptedException ignored) {
                                    }
                                    carry = 1;
                                } else {
                                    carry = 0;
                                }
                            } else {
                                carry = !KeyBuffEmpty() ? 1 : 0;
                            }
                        } else {
                            carry = (((1 << (kNutBitMap[opcode >>> 6] & 0x1f)) & g_calc.getInt(100)) != 0) ? 1 : 0;
                        }
                        continue mainLoop;
                    case 4: {
                        g_calc.putLong(0x10,
                            (((long) (opcode >>> 6)) << ((int) ptBitShift & 0x3f)) +
                            (g_calc.getLong(0x10) & ~ptNibbleMask));
                        int pqOff = getPqOffset();
                        regIdx = g_calc.getInt(pqOff);
                        nibbleIdx = (regIdx != 0) ? (regIdx - 1) : 0xd;
                        g_calc.putInt(pqOff, nibbleIdx);
                        break;
                    }
                    case 5: {
                        int pqOff = getPqOffset();
                        if ((opcode >>> 6) != 0xf) {
                            carry = (g_calc.getInt(pqOff) == kNutBitMap[opcode >>> 6]) ? 1 : 0;
                            continue mainLoop;
                        }
                        regIdx = g_calc.getInt(pqOff);
                        nibbleIdx = (regIdx != 0) ? (regIdx - 1) : 0xd;
                        g_calc.putInt(pqOff, nibbleIdx);
                        break;
                    }
                    case 6:
                        carry = 0;
                        switch (opcode >>> 6) {
                        case 0: {
                            g_calc.put(99, (byte) 0);
                            alwaysupdate = true;
                            updatescreen();
                            long remaining = temporaryDisplayDelayMs;
                            boolean isProgramRunning = (g_calc.getInt(100) & (1 << 2)) != 0;
                            if (!isProgramRunning) {
                                if (holdDisplayStartMs != 0L) {
                                    long heldMs =
                                            Math.max(
                                                    0L,
                                                    System.currentTimeMillis() - holdDisplayStartMs);
                                    holdDisplayStartMs = 0L;
                                    if (heldMs >= KEY_HOLD_IMMEDIATE_RELEASE_MS) {
                                        remaining = 0L;
                                    } else {
                                        remaining =
                                                Math.min(
                                                        remaining,
                                                        Math.max(0L, KEY_TAP_PREVIEW_MS - heldMs));
                                    }
                                } else {
                                    remaining = Math.min(remaining, KEY_TAP_PREVIEW_MS);
                                }
                            }
                            while (remaining > 0L && KeyBuffEmpty()) {
                                long slice = Math.min(25L, remaining);
                                try {
                                    Thread.sleep(slice);
                                } catch (InterruptedException ignored) {
                                    break;
                                }
                                remaining -= slice;
                            }
                            g_calc.putLong(0x10, g_calc.getLong(0x10) & 0xfffffffffffff000L);
                            carry = 0;
                            break;
                        }
                        case 1: {
                            int shift = (g_calc.getInt(getPqOffset()) << 2) & 0x3f;
                            g_calc.putInt(0x38, (int) (g_calc.getLong(0x10) >>> shift) & 0xff);
                            carry = 0;
                            break;
                        }
                        case 2: {
                            int shift = (g_calc.getInt(getPqOffset()) << 2) & 0x3f;
                            regResult = g_calc.getLong(0x10) & ~(0xffL << shift);
                            wpMask = (g_calc.getInt(0x38) & 0xffffffffL) << shift;
                            g_calc.putLong(0x10, regResult | wpMask);
                            carry = 0;
                            continue mainLoop;
                        }
                        case 3: {
                            regResult = g_calc.getLong(0x10);
                            int shift = (g_calc.getInt(getPqOffset()) << 2) & 0x3f;
                            g_calc.putLong(0x10,
                                (regResult & ~(0xffL << shift)) |
                                ((g_calc.getInt(0x38) & 0xffffffffL) << shift));
                            g_calc.putInt(0x38, (int) (regResult >>> shift) & 0xff);
                            carry = 0;
                            break;
                        }
                        case 4:
                            g_calc.put(99, (byte) 0);
                            alwaysupdate = true;
                            updatescreen();
                            carry = 0;
                            do {
                                if (System_ == 0) break;
                                try { Thread.sleep(150L); } catch (InterruptedException ignored) {}
                                carry++;
                            } while (Integer.compareUnsigned(carry, 0x80) < 0);
                            g_calc.putLong(0x10, (g_calc.getLong(0x10) & 0xfffffffffffff000L) | 1L);
                            carry = 0;
                            break;
                        case 5:
                            g_calc.putLong(0x20, g_calc.getLong(0x10));
                            carry = 0;
                            break;
                        case 6:
                            g_calc.putLong(0x10, g_calc.getLong(0x20));
                            carry = 0;
                            break;
                        case 7: {
                            long fieldSel = g_calc.getLong(0x20);
                            g_calc.putLong(0x20, g_calc.getLong(0x10));
                            g_calc.putLong(0x10, fieldSel);
                            carry = 0;
                            break;
                        }
                        case 0xd:
                            g_calc.putInt(100, g_calc.get(0x10) & 0xff);
                            carry = 0;
                            break;
                        case 0xe:
                            regResult = g_calc.getInt(100) & 0xffffffffL;
                            wpMask = g_calc.getLong(0x10) & 0xffffffffffffff00L;
                            g_calc.putLong(0x10, wpMask | regResult);
                            carry = 0;
                            continue mainLoop;
                        case 0xf:
                            carry = g_calc.getInt(100);
                            g_calc.putInt(100, (g_calc.get(0x10) & 0xff) | (carry & 0xff00));
                            g_calc.put(0x10, (byte) (carry & 0xff));
                            carry = 0;
                            break;
                        }
                        continue mainLoop;
                    case 7:
                        opcode = opcode >>> 6;
                        if (opcode != 7) {
                            int pqOff = getPqOffset();
                            if (opcode == 0xf) {
                                int cur = g_calc.getInt(pqOff);
                                if (cur != 0xd) {
                                    carry = cur + 1;
                                } else {
                                    carry = 0;
                                }
                                g_calc.putInt(pqOff, carry);
                            } else {
                                carry = kNutBitMap[opcode];
                                g_calc.putInt(pqOff, carry);
                            }
                            carry = carry * 4;
                            ptBitShift = carry & 0xffffffffL;
                            ptNibbleMask = 0xfL << ((int) ptBitShift & 0x3f);
                            fieldMasks[2] = ~(0xffffffffffffffL << ((carry + 4) & 0x3f)) & 0xffffffffffffffL;
                            fieldShifts[0] = (byte) carry;
                            fieldShifts[2] = 0;
                            fieldMasks[0] = ptNibbleMask;
                            carry = g_calc.getInt(0x28);
                            prevCarry = g_calc.getInt(0x2c);
                            fieldShifts[2] = 0;
                            wpMask = (~0L) << ((carry << 2) & 0x3f);
                            if (Integer.compareUnsigned(carry, prevCarry) <= 0) {
                                wpMask &= ~((~0L) << ((prevCarry * 4 + 4) & 0x3f));
                            }
                            fieldMasks[4] = wpMask & 0xffffffffffffffL;
                            fieldShifts[4] = (byte) (carry << 2);
                            carry = 0;
                            fieldMasks[0] = ptNibbleMask;
                            continue mainLoop;
                        }
                        carry = ((((int) g_calc.getLong(0x10)) >>> 4) ^ 0xffffffff) | 0xffffff00;
                        g_calc.putLong(0x10, (g_calc.getLong(0x10) & 0xfffffffffffff000L) | 0x37L);
                        updatescreen();
                        do {
                            carry = carry + 1;
                            if (carry == 0) break;
                            try { Thread.sleep(10L); } catch (InterruptedException ignored) {}
                        } while (System_ != 0 && KeyBuffEmpty());
                        carry = 0;
                        if (System_ != 0 && KeyBuffEmpty()) {
                            wpMask = g_calc.getLong(0x10) & 0xfffffffffffff000L;
                            g_calc.putLong(0x10, wpMask);
                            carry = 1;
                        }
                        continue mainLoop;
                    case 8: {
                        carry = 0;
                        int sub8 = opcode >>> 6;
                        switch (sub8) {
                        case 0:
                            carry = (g_calc.getInt(0x3c) - 1) & 3;
                            g_calc.putInt(0x3c, carry);
                            g_calc.putLong(0x40 + carry * 8, 0L);
                            carry = 0;
                            continue mainLoop;
                        case 1:
                            g_calc.put(99, (byte) 0);
                            holdDisplayStartMs = 0L;
                            updatescreen();
                            return;
                        case 2:
                            carry = g_calc.getInt(0x28) * 4;
                            ptBitShift = carry & 0xffffffffL;
                            g_calc.putLong(0x30, 0x28L);
                            ptNibbleMask = 0xfL << ((int) ptBitShift & 0x3f);
                            fieldShifts[0] = (byte) carry;
                            fieldMasks[0] = ptNibbleMask;
                            fieldMasks[2] = ~(0xffffffffffffffL << ((carry + 4) & 0x3f)) & 0xffffffffffffffL;
                            fieldShifts[2] = 0;
                            wpMask = (~0L) << ((int) ptBitShift & 0x3f);
                            if (Integer.compareUnsigned(g_calc.getInt(0x28), g_calc.getInt(0x2c)) <= 0) {
                                wpMask &= ~((~0L) << ((g_calc.getInt(0x2c) * 4 + 4) & 0x3f));
                            }
                            fieldMasks[4] = wpMask & 0xffffffffffffffL;
                            fieldShifts[4] = (byte) carry;
                            carry = 0;
                            continue mainLoop;
                        case 3:
                            carry = g_calc.getInt(0x2c) * 4;
                            ptBitShift = carry & 0xffffffffL;
                            g_calc.putLong(0x30, 0x2cL);
                            ptNibbleMask = 0xfL << ((int) ptBitShift & 0x3f);
                            fieldMasks[2] = ~(0xffffffffffffffL << ((carry + 4) & 0x3f)) & 0xffffffffffffffL;
                            prevCarry = g_calc.getInt(0x28) << 2;
                            wpMask = (~0L) << (prevCarry & 0x3f);
                            fieldShifts[0] = (byte) carry;
                            fieldShifts[2] = 0;
                            fieldMasks[0] = ptNibbleMask;
                            if (Integer.compareUnsigned(g_calc.getInt(0x28), g_calc.getInt(0x2c)) <= 0) {
                                wpMask &= ~((~0L) << ((carry + 4) & 0x3f));
                            }
                            fieldMasks[4] = wpMask & 0xffffffffffffffL;
                            fieldShifts[4] = (byte) prevCarry;
                            carry = 0;
                            continue mainLoop;
                        case 4:
                            carry = (g_calc.getInt(0x28) == g_calc.getInt(0x2c)) ? 1 : 0;
                            continue mainLoop;
                        default:
                            continue mainLoop;
                        case 6:
                            g_calc.putLong(0x00, 0L);
                            g_calc.putLong(0x08, 0L);
                            g_calc.putLong(0x10, 0L);
                            carry = 0;
                            continue mainLoop;
                        case 7:
                            nextPc = (pc & 0xff00) | ((int) ((g_calc.getLong(0x10) >>> 12) & 0xffL));
                            carry = 0;
                            continue mainLoop;
                        case 8: {
                            boolean hasCarry = KeyBuffEmpty();
                            wpMask = g_calc.getLong(0x10) & 0xfffffffffff00fffL;
                            if (!hasCarry) {
                                regResult = KeyBuffGetKey();
                                wpMask |= ((long) keycodesFromRowColCode[(int) regResult]) << 12;
                            }
                            g_calc.putLong(0x10, wpMask);
                            carry = 0;
                            continue mainLoop;
                        }
                        case 9:
                            g_calc.put(0x60, (byte) 1);
                            carry = 0;
                            continue mainLoop;
                        case 10:
                            g_calc.put(0x60, (byte) 0);
                            carry = 0;
                            continue mainLoop;
                        case 0xb:
                            if ((rom[pcPlus1] & 0xffff) == 800) {
                                g_calc.put(0x61, (byte) 0);
                                pcPlus1 = pc + 2;
                            } else {
                                g_calc.put(0x61, (byte) 1);
                            }
                            g_calc.put(99, (byte) 0);
                            updatescreen();
                            nextPc = pcPlus1;
                            carry = 0;
                            continue mainLoop;
                        case 0xc:
                            g_calc.put(0x61, (byte) (g_calc.get(0x61) ^ 1));
                            updatescreen();
                            g_calc.put(99, (byte) 0);
                            carry = 0;
                            continue mainLoop;
                        case 0xd:
                            carry = 0;
                            if (prevCarry == 0) continue mainLoop;
                            break;
                        case 0xe:
                            carry = 0;
                            if (prevCarry != 0) continue mainLoop;
                            break;
                        case 0xf:
                            break;
                        }
                        carry = (g_calc.getInt(0x3c) - 1) & 3;
                        g_calc.putInt(0x3c, carry);
                        nextPc = (int) g_calc.getLong(0x40 + carry * 8);
                        g_calc.putLong(0x40 + carry * 8, 0L);
                        carry = 0;
                        continue mainLoop;
                    }
                    case 9:
                        g_calc.put(0x7e8, (byte) kNutRamBank[opcode >>> 6]);
                        carry = 0;
                        continue mainLoop;
                    case 10:
                        g_calc.put(0x7e9, (byte) ((opcode >>> 6) & 0xff));
                        carry = 0;
                        if (((opcode & 0x3fc0) != 0x200) || ((g_calc.get(0x7e8) & 0xff) != 0)) {
                            int ramOff = ((opcode >>> 6) & 0xff) * 8 + (g_calc.get(0x7e8) & 0xff) * 0x80 + 0x68;
                            g_calc.putLong(ramOff, g_calc.getLong(0x10));
                        }
                        continue mainLoop;
                    default:
                        continue mainLoop;
                    case 0xc:
                        carry = 0;
                        switch (opcode >>> 6) {
                        case 0:
                            g_calc.put(99, (byte) (g_calc.get(99) ^ 1));
                            updatescreen();
                            nextPc = pcPlus1;
                            carry = 0;
                            continue mainLoop;
                        case 1:
                            g_calc.putLong(0x18, g_calc.getLong(0x10));
                            carry = 0;
                            continue mainLoop;
                        case 2:
                            g_calc.putLong(0x10, g_calc.getLong(0x18));
                            carry = 0;
                            continue mainLoop;
                        case 3: {
                            long tmp = g_calc.getLong(0x10);
                            g_calc.putLong(0x10, g_calc.getLong(0x18));
                            g_calc.putLong(0x18, tmp);
                            carry = 0;
                            continue mainLoop;
                        }
                        case 4:
                            regResult = rom[pc + 1] & 0xffffL;
                            pcPlus1 = pc + 2;
                            wpMask = g_calc.getLong(0x10) & 0xfffffffffffff000L;
                            g_calc.putLong(0x10, wpMask | regResult);
                            nextPc = pcPlus1;
                            carry = 0;
                            continue mainLoop;
                        case 5:
                            carry = g_calc.getInt(0x3c);
                            g_calc.putLong(0x40 + (carry & 3) * 8, (g_calc.getLong(0x10) >>> 12) & 0xffffL);
                            g_calc.putInt(0x3c, (carry + 1) & 3);
                            carry = 0;
                            continue mainLoop;
                        case 6: {
                            wpMask = g_calc.getLong(0x10);
                            carry = (g_calc.getInt(0x3c) - 1) & 3;
                            g_calc.putInt(0x3c, carry);
                            int ret_idx = (int) g_calc.getLong(0x40 + carry * 8);
                            g_calc.putLong(0x40 + carry * 8, 0L);
                            wpMask &= 0xfffffff0000fffL;
                            regResult = (((long) (ret_idx - 1) << 12) & 0xfffff000L);
                            break;
                        }
                        default:
                            continue mainLoop;
                        case 8:
                            wpMask = KeyBuffGetKey();
                            nextPc = ((keycodesFromRowColCode[(int) wpMask] | 0xff00) & pc);
                            carry = 0;
                            continue mainLoop;
                        case 9: {
                            int bank = kNutRamBank[(int) ((g_calc.getLong(0x10) >>> 4) & 0xfL)];
                            g_calc.put(0x7e9, (byte) (g_calc.getLong(0x10) & 0xfL));
                            g_calc.put(0x7e8, (byte) bank);
                            carry = 0;
                            continue mainLoop;
                        }
                        case 10: {
                            int bank = g_calc.get(0x7e8) & 0xff;
                            int off = bank * 0x80 + 0x68;
                            Arrays.fill(g_calcBytes, off, off + 0x80, (byte) 0);
                            carry = 0;
                            continue mainLoop;
                        }
                        case 0xb:
                            carry = 0;
                            if (((g_calc.get(0x7e8) & 0xff) != 0) || ((g_calc.get(0x7e9) & 0xff) != 8)) {
                                int ramOff = (g_calc.get(0x7e9) & 0xff) * 8 + (g_calc.get(0x7e8) & 0xff) * 0x80 + 0x68;
                                g_calc.putLong(ramOff, g_calc.getLong(0x10));
                            }
                            continue mainLoop;
                        case 0xc:
                            carry = 0;
                            regValB = rom[(int) ((g_calc.getLong(0x10) >>> 12) & 0xffffL)] & 0xffffL;
                            regResult = g_calc.getLong(0x10) & 0xfffffffffffff000L;
                            g_calc.putLong(0x10, regResult | regValB);
                            continue mainLoop;
                        case 0xd:
                            wpMask = g_calc.getLong(0x10);
                            regResult = g_calc.getLong(0x00);
                            break;
                        case 0xe:
                            g_calc.putLong(0x10, g_calc.getLong(0x00) & g_calc.getLong(0x10));
                            carry = 0;
                            continue mainLoop;
                        }
                        g_calc.putLong(0x10, regResult | wpMask);
                        carry = 0;
                        continue mainLoop;
                    case 0xe:
                        opcode = opcode >>> 6;
                        if (opcode == 0) {
                            opcode = g_calc.get(0x7e9) & 0xff;
                        } else {
                            g_calc.put(0x7e9, (byte) (opcode & 0xff));
                        }
                        wpMask = g_calc.getLong((opcode & 0xff) * 8 + (g_calc.get(0x7e8) & 0xff) * 0x80 + 0x68);
                        g_calc.putLong(0x10, wpMask);
                        carry = 0;
                        if (((((g_calc.get(0x7e8) & 0xff) * 0x10) + (opcode & 0xff)) & 0xffff) == 0x19) {
                            carry = 0;
                            if ((((int) wpMask >>> 7) & 1) == 0) {
                                g_calc.putLong(0x10, wpMask | 0x7fL);
                            } else {
                                g_calc.putLong(0x10, wpMask & 0xffffffffffff00L);
                            }
                        }
                        continue mainLoop;
                    case 0xf: {
                        long regC = g_calc.getLong(0x10);
                        int shiftAmt = kNutBitMap[opcode >>> 6] << 2;
                        long nextC = ((regC << ((0x38 - shiftAmt) & 0x3f)) |
                                      (regC >>> (shiftAmt & 0x3f))) & 0xffffffffffffffL;
                        g_calc.putLong(0x10, nextC);
                        carry = 0;
                        continue mainLoop;
                    }
                    }
                    // Shared tail for cases 4 and 5
                    carry = nibbleIdx * 4;
                    ptBitShift = carry & 0xffffffffL;
                    ptNibbleMask = 0xfL << ((int) ptBitShift & 0x3f);
                    fieldShifts[0] = (byte) carry;
                    fieldShifts[2] = 0;
                    fieldMasks[0] = ptNibbleMask;
                    fieldMasks[2] = ~(0xffffffffffffffL << ((carry + 4) & 0x3f)) & 0xffffffffffffffL;
                    carry = g_calc.getInt(0x28);
                    prevCarry = g_calc.getInt(0x2c);
                    fieldShifts[2] = 0;
                    wpMask = (~0L) << ((carry << 2) & 0x3f);
                    if (Integer.compareUnsigned(carry, prevCarry) <= 0) {
                        wpMask &= ~((~0L) << ((prevCarry * 4 + 4) & 0x3f));
                    }
                    fieldMasks[4] = wpMask & 0xffffffffffffffL;
                    fieldShifts[4] = (byte) (carry << 2);
                    carry = 0;
                    fieldMasks[0] = ptNibbleMask;
                    continue mainLoop;
                }
                carry = 0;
                if (prevCarry == ((opcode & 4) >>> 2)) {
                    nextPc = pcPlus1 + ((opcode >>> 3) - 1);
                    carry = 0;
                    if ((opcode & 0x200) != 0) {
                        nextPc = pcPlus1 + ((opcode >>> 3) - 1) - 0x80;
                    }
                }
                continue mainLoop;
            }
            // opType == 2 (Arithmetic / Register operations)
            carry = prevCarry;
            int fieldIdx = (opcode >>> 2) & 7;
            switch (opcode >>> 5) {
            case 0:
                g_calc.putLong(0x00, g_calc.getLong(0x00) & ~fieldMasks[fieldIdx]);
                carry = 0;
                continue mainLoop;
            case 1:
                g_calc.putLong(0x08, g_calc.getLong(0x08) & ~fieldMasks[fieldIdx]);
                carry = 0;
                continue mainLoop;
            case 2:
                g_calc.putLong(0x10, g_calc.getLong(0x10) & ~fieldMasks[fieldIdx]);
                carry = 0;
                continue mainLoop;
            case 3:
                regResult = fieldMasks[fieldIdx];
                wpMask = g_calc.getLong(0x00);
                g_calc.putLong(0x00, (wpMask & ~regResult) | (regResult & g_calc.getLong(0x08)));
                g_calc.putLong(0x08, (wpMask & regResult) | (g_calc.getLong(0x08) & ~regResult));
                carry = 0;
                continue mainLoop;
            case 4:
                g_calc.putLong(0x08,
                    (g_calc.getLong(0x00) & fieldMasks[fieldIdx]) |
                    (g_calc.getLong(0x08) & ~fieldMasks[fieldIdx]));
                carry = 0;
                continue mainLoop;
            case 5:
                regResult = g_calc.getLong(0x10);
                wpMask = fieldMasks[fieldIdx];
                g_calc.putLong(0x10, (g_calc.getLong(0x00) & wpMask) | (regResult & ~wpMask));
                g_calc.putLong(0x00, (g_calc.getLong(0x00) & ~wpMask) | (wpMask & regResult));
                carry = 0;
                continue mainLoop;
            case 6:
                regResult = g_calc.getLong(0x10) & ~fieldMasks[fieldIdx];
                wpMask = g_calc.getLong(0x08) & fieldMasks[fieldIdx];
                g_calc.putLong(0x10, wpMask | regResult);
                carry = 0;
                continue mainLoop;
            case 7:
                regResult = fieldMasks[fieldIdx];
                wpMask = g_calc.getLong(0x08);
                g_calc.putLong(0x08, (wpMask & ~regResult) | (regResult & g_calc.getLong(0x10)));
                g_calc.putLong(0x10, (wpMask & regResult) | (g_calc.getLong(0x10) & ~regResult));
                carry = 0;
                continue mainLoop;
            case 8:
                carry = 0;
                fieldMask = g_calc.getLong(0x00) & ~fieldMasks[fieldIdx];
                wpMask = g_calc.getLong(0x10) & fieldMasks[fieldIdx];
                g_calc.putLong(0x00, wpMask | fieldMask);
                continue mainLoop;
            case 9:
            case 10: {
                regResult = g_calc.getLong(0x00);
                wpMask = ((opcode >>> 5) == 9) ? g_calc.getLong(0x08) : g_calc.getLong(0x10);
                fieldMask = fieldMasks[fieldIdx];
                wpMask &= fieldMask;
                regValA = fieldMask & regResult;
                if (g_calc.get(0x60) == 0) {
                    wpMask = dcbAddAdjust(regValA, wpMask);
                    regResult = g_calc.getLong(0x00);
                } else {
                    wpMask = regValA + wpMask;
                }
                g_calc.putLong(0x00, (regResult & ~fieldMask) | (wpMask & fieldMask));
                carry = ((wpMask & ~fieldMask) != 0) ? 1 : 0;
                continue mainLoop;
            }
            case 0xb:
                regResult = g_calc.getLong(0x00);
                fieldMask = fieldMasks[fieldIdx];
                wpMask = (1L << (fieldShifts[fieldIdx] & 0x3f)) & fieldMask;
                regValA = fieldMask & regResult;
                if (g_calc.get(0x60) == 0) {
                    wpMask = dcbAddAdjust(regValA, wpMask);
                    regResult = g_calc.getLong(0x00);
                } else {
                    wpMask = wpMask + regValA;
                }
                g_calc.putLong(0x00, (regResult & ~fieldMask) | (wpMask & fieldMask));
                carry = ((wpMask & ~fieldMask) != 0) ? 1 : 0;
                continue mainLoop;
            case 0xc:
            case 0xd:
            case 0xe: {
                wpMask = g_calc.getLong(0x00);
                regValA = fieldMasks[fieldIdx];
                byte mode = g_calc.get(0x60);
                regValB = regValA & wpMask;
                if ((opcode >>> 5) == 0xc) {
                    regResult = regValA & g_calc.getLong(0x08);
                } else if ((opcode >>> 5) == 0xd) {
                    regResult = (1L << (fieldShifts[fieldIdx] & 0x3f)) & regValA;
                } else {
                    regResult = regValA & g_calc.getLong(0x10);
                }
                boolean borrow = Long.compareUnsigned(regValB, regResult) < 0;
                fieldMask = regValB - regResult;
                carry = borrow ? 1 : 0;
                if (mode == 0) {
                    fieldMask = dcbSubAdjust(regResult, regValB);
                    wpMask = g_calc.getLong(0x00);
                }
                wpMask &= ~regValA;
                fieldMask &= regValA;
                g_calc.putLong(0x00, wpMask | fieldMask);
                continue mainLoop;
            }
            case 0xf:
                regValA = g_calc.getLong(0x10);
                fieldMask = fieldMasks[fieldIdx];
                regResult = fieldMask & regValA;
                wpMask = regResult;
                if (g_calc.get(0x60) == 0) {
                    wpMask = dcbAddAdjust(regResult, wpMask);
                    regValA = g_calc.getLong(0x10);
                } else {
                    wpMask = regResult << 1;
                }
                break;
            case 0x10:
                regValA = g_calc.getLong(0x10);
                fieldMask = fieldMasks[fieldIdx];
                regResult = fieldMask & regValA;
                wpMask = fieldMask & g_calc.getLong(0x00);
                if (g_calc.get(0x60) == 0) {
                    wpMask = dcbAddAdjust(regResult, wpMask);
                    regValA = g_calc.getLong(0x10);
                } else {
                    wpMask = regResult + wpMask;
                }
                break;
            case 0x11:
                regValA = g_calc.getLong(0x10);
                fieldMask = fieldMasks[fieldIdx];
                wpMask = (1L << (fieldShifts[fieldIdx] & 0x3f)) & fieldMask;
                regResult = fieldMask & regValA;
                if (g_calc.get(0x60) == 0) {
                    wpMask = dcbAddAdjust(regResult, wpMask);
                    regValA = g_calc.getLong(0x10);
                } else {
                    wpMask = wpMask + regResult;
                }
                break;
            case 0x12:
            case 0x13: {
                regValA = fieldMasks[fieldIdx];
                regResult = g_calc.getLong(0x10);
                byte mode = g_calc.get(0x60);
                if ((opcode >>> 5) == 0x12) {
                    fieldMask = regValA & g_calc.getLong(0x00);
                    wpMask = regValA & regResult;
                } else {
                    fieldMask = regValA & regResult;
                    wpMask = (1L << (fieldShifts[fieldIdx] & 0x3f)) & regValA;
                }
                regValB = fieldMask - wpMask;
                carry = (Long.compareUnsigned(fieldMask, wpMask) < 0) ? 1 : 0;
                if (mode == 0) {
                    regValB = dcbSubAdjust(wpMask, fieldMask);
                    regResult = g_calc.getLong(0x10);
                }
                regResult &= ~regValA;
                regValB &= regValA;
                g_calc.putLong(0x10, regResult | regValB);
                continue mainLoop;
            }
            case 0x14:
                regResult = g_calc.getLong(0x10);
                regValA = fieldMasks[fieldIdx];
                wpMask = regValA & regResult;
                carry = (wpMask != 0) ? 1 : 0;
                if (g_calc.get(0x60) == 0) {
                    regValB = dcbSubAdjust(wpMask, 0L);
                    regResult = g_calc.getLong(0x10);
                } else {
                    regValB = -wpMask;
                }
                regResult &= ~regValA;
                regValB &= regValA;
                g_calc.putLong(0x10, regResult | regValB);
                continue mainLoop;
            case 0x15: {
                wpMask = g_calc.getLong(0x10);
                regValA = fieldMasks[fieldIdx];
                byte mode;
                if (g_calc.get(0x60) == 0) {
                    fieldMask = dcbSubAdjust(regValA & wpMask, 0L);
                    wpMask = g_calc.getLong(0x10);
                    mode = g_calc.get(0x60);
                } else {
                    fieldMask = -(regValA & wpMask);
                    mode = 1;
                }
                fieldMask &= regValA;
                regValB = (wpMask & ~regValA) | fieldMask;
                g_calc.putLong(0x10, regValB);
                wpMask = (1L << (fieldShifts[fieldIdx] & 0x3f)) & regValA;
                if (mode == 0) {
                    fieldMask = dcbSubAdjust(wpMask, fieldMask);
                    regValB = g_calc.getLong(0x10);
                } else {
                    fieldMask = fieldMask - wpMask;
                }
                wpMask = (regValB & ~regValA) | (fieldMask & regValA);
                g_calc.putLong(0x10, wpMask);
                carry = 1;
                continue mainLoop;
            }
            case 0x16:
                wpMask = g_calc.getLong(0x08);
                carry = ((fieldMasks[fieldIdx] & wpMask) != 0) ? 1 : 0;
                continue mainLoop;
            case 0x17:
                wpMask = g_calc.getLong(0x10);
                carry = ((fieldMasks[fieldIdx] & wpMask) != 0) ? 1 : 0;
                continue mainLoop;
            case 0x18:
                wpMask = g_calc.getLong(0x00);
                regValA = fieldMasks[fieldIdx];
                regResult = g_calc.getLong(0x10);
                carry = (Long.compareUnsigned(regValA & wpMask, regResult & regValA) < 0) ? 1 : 0;
                continue mainLoop;
            case 0x19:
                regValA = fieldMasks[fieldIdx];
                wpMask = g_calc.getLong(0x00);
                regResult = g_calc.getLong(0x08);
                carry = (Long.compareUnsigned(regValA & wpMask, regResult & regValA) < 0) ? 1 : 0;
                continue mainLoop;
            case 0x1a:
                wpMask = g_calc.getLong(0x00);
                carry = ((fieldMasks[fieldIdx] & wpMask) != 0) ? 1 : 0;
                continue mainLoop;
            case 0x1b:
                carry = (((g_calc.getLong(0x10) ^ g_calc.getLong(0x00)) & fieldMasks[fieldIdx]) != 0) ? 1 : 0;
                continue mainLoop;
            case 0x1c:
                wpMask = fieldMasks[fieldIdx];
                regResult = g_calc.getLong(0x00) & ~wpMask;
                wpMask = wpMask & ((wpMask & g_calc.getLong(0x00)) >>> 4);
                g_calc.putLong(0x00, wpMask | regResult);
                carry = 0;
                continue mainLoop;
            case 0x1d:
                wpMask = fieldMasks[fieldIdx];
                g_calc.putLong(0x08,
                    (wpMask & ((wpMask & g_calc.getLong(0x08)) >>> 4)) |
                    (g_calc.getLong(0x08) & ~wpMask));
                carry = 0;
                continue mainLoop;
            case 0x1e:
                wpMask = fieldMasks[fieldIdx];
                regResult = g_calc.getLong(0x10) & ~wpMask;
                wpMask = wpMask & ((wpMask & g_calc.getLong(0x10)) >>> 4);
                g_calc.putLong(0x10, wpMask | regResult);
                nextPc = pcPlus1;
                carry = 0;
                continue mainLoop;
            case 0x1f:
                wpMask = fieldMasks[fieldIdx];
                regResult = g_calc.getLong(0x00) & ~wpMask;
                wpMask = wpMask & ((wpMask & g_calc.getLong(0x00)) << 4);
                g_calc.putLong(0x00, wpMask | regResult);
                carry = 0;
                continue mainLoop;
            default:
                continue mainLoop;
            }
            // Shared tail for cases 0xf, 0x10, 0x11
            g_calc.putLong(0x10, (regValA & ~fieldMask) | (wpMask & fieldMask));
            carry = ((wpMask & ~fieldMask) != 0) ? 1 : 0;
        }
    }
}
